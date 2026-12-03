# ABAC 集成步骤记录

> 三种权限管理方式集成记录之一。RBAC 见 [10-rbac-integration.md](10-rbac-integration.md)，ACL 见 [12-acl-integration.md](12-acl-integration.md)。
> 技术栈：Spring Boot 2.6.5 / Spring Security 5.6 / Java 11 / Spring Data JPA。本次为**纯增量集成**，未改动现有核心逻辑。

## 0. 设计目标

ABAC（基于属性的访问控制）：判定依据是**主体属性、资源属性、环境属性 + 请求操作**，而不是「权限码在不在列表里」。
同一个人在不同资源、不同时刻会得到不同结果。典型差异：管理员角色再大，非工作时间也读不了高敏资源（环境属性 DENY 压过角色 ALLOW）。

架构对齐 XACML 的角色划分：

| 角色 | 本模块实现 |
| --- | --- |
| PEP（执行点） | `@PreAuthorize("@abac.canRead(...)")` 方法拦截 + `AbacService.canRead/canWrite` |
| PDP（判定点） | `AbacPolicyEngine`（deny-overrides 合并） |
| PIP（属性源） | `AbacService.context()`：主体取自 SecurityContext，资源取自 `sec_document`，环境取自请求时刻 |
| PAP（策略管理） | 策略即代码：实现 `AbacPolicy` 的 `@Component` 自动注册 |

## 1. 新增文件清单

```
domain/entity/SecDocument.java                 演示资源（owner/status/sensitivity 属性）
domain/repo/SecDocumentRepository.java
security/abac/AbacContext.java                 不可变属性上下文 + 属性名契约
security/abac/AbacPolicy.java                  策略接口，三态 ALLOW/DENY/ABSTAIN
security/abac/AbacDecision.java                判定结果 + 每条策略的评估轨迹
security/abac/AbacPolicyEngine.java            PDP，bean 名 abacEngine
security/abac/AbacService.java                 PEP 门面，bean 名 abac（SpEL @abac 引用它）
security/abac/policy/AdminBypassPolicy.java    主体带 ROLE_ADMIN → ALLOW
security/abac/policy/OwnerPolicy.java          resource.owner == subject.username 且 read/write → ALLOW
security/abac/policy/PublishedReadPolicy.java  status=published 且 read → ALLOW
security/abac/policy/SensitiveWorkHoursPolicy.java  sensitivity=high 且 hour∉[9,18) → DENY
web/AbacDemoController.java                    /api/abac/** 演示入口
bootstrap/AuthorizationDemoDataInitializer.java  演示文档种子（与 ACL 共用，独立于账号初始化器）
```

## 2. 集成步骤（可以此顺序重放）

### 步骤 1：定义资源与属性

新增 `SecDocument` 实体（表 `sec_document`）：`title`、`owner`（属主用户名）、`status`（draft/published/archived）、`sensitivity`（normal/high）。
`ddl-auto: update` 自动建表；`db/schema-mysql.sql` 已同步追加参考 DDL。
owner 不建外键，与账号初始化器互不依赖执行顺序。

### 步骤 2：定义属性上下文契约

`AbacContext` 集中定义属性名常量，三组属性不可变（策略只读不写，避免前一条策略改属性影响后一条）。
取值方法为 `subjectAttr(name)` / `resourceAttr(name)` / `environmentAttr(name)`（避开 Lombok 生成的同名 getter）：

```
subject.username / subject.authorities
resource.type / resource.owner / resource.status / resource.sensitivity
environment.hour
action: read / write
```

### 步骤 3：定义策略接口与合并语义

`AbacPolicy.evaluate(context)` 返回三态：
- **ALLOW**：属性满足条件，允许；
- **DENY**：属性触发拒绝条件，一票否决；
- **ABSTAIN**：本策略不适用，交给其他策略。

`AbacPolicyEngine.decide()` 按 **deny-overrides** 合并：任何 DENY 立即拒绝（短路）；否则至少一条 ALLOW 放行；全部 ABSTAIN **默认拒绝**——没有策略认领的请求不允许顺手放行。每条评估记入 `AbacDecision.traces`，结果可解释。

### 步骤 4：实现四条示例策略

全部标 `@Component`，引擎构造注入 `List<AbacPolicy>` 自动收集（与模块既有扩展点风格一致，参照 `LoginGuard`/`TokenCustomizer`）。新增策略只需再写一个实现类，不改引擎。

### 步骤 5：实现 PEP 门面并组装属性

`AbacService`（bean 名 `abac`）：
- `canRead/canWrite(Authentication, Long)`：布尔入口，给 `@PreAuthorize` 用；
- `decide(authentication, documentId, action)`：查资源（不存在按业务错误 400），取 `Asia/Shanghai` 当前小时，组装上下文交引擎；
- `decide(authentication, document, action, hour)`：纯属性判定重载，不查库不读时钟，**单元测试直接构造环境属性**，用例与运行时刻无关。

主体属性从 `SecurityUser`/`Authentication` 提取；权限列表与 `hasRole`/`hasAuthority` 同源（登录时已摊平），ABAC 不重复查角色继承表。

### 步骤 6：接入方法安全（MethodSecurityConfig 仅补一行 bean 解析器）

`AbacDemoService` 沿用既有 `MethodDemoService` 的注解风格：

```java
@PreAuthorize("@abac.canRead(authentication, #id)")
public DocumentView read(Long id) { ... }
```

SpEL 的 `@abac` 是 bean 引用，`authentication` 是表达式根对象自带的当前认证。
`prePostEnabled` 既有开关已生效，但自定义 `createExpressionHandler()` 新建的处理器**没有注入 ApplicationContext，bean 解析器为空**，
`@abac` 会抛 `EL1057E: No bean resolver registered`（集成时实测踩到）。修复：构造器注入 `ApplicationContext`，在 `createExpressionHandler()` 里补一行：

```java
handler.setApplicationContext(applicationContext);
```

Spring Security 5.6 的 `AbstractSecurityExpressionHandler.setApplicationContext` 内部会创建 `BeanFactoryResolver`，
并在每次 `createEvaluationContext` 时注册进 SpEL 上下文（注意 5.6 没有公开的 `setBeanResolver` 方法，勿照搬新版写法）。
这是对既有配置的唯一改动：只增加解析能力，角色继承、PermissionEvaluator 与现有全部注解表达式行为不变。
拒绝时方法拦截器抛 `AccessDeniedException` → 403。

### 步骤 7：登记 URL 规则

`WebSecurityConfig.apiChain` 在 `/api/method/**` 之后追加一行：

```java
.antMatchers("/api/abac/**", "/api/acl/**", "/api/authz/**").authenticated()
```

链上只要求已登录，细粒度全在策略引擎——与 `/api/method/**` 的既有设计一致。
**注意兜底链 `anyRequest().denyAll()`：新演示接口必须显式登记进 apiChain，否则 404/403。**

### 步骤 8：演示接口与种子数据

`AbacDemoController`：

| 接口 | 说明 |
| --- | --- |
| `GET /api/abac/docs` | 列出演示文档（属性原样带出） |
| `GET /api/abac/docs/{id}` | 注解判定读权限 |
| `PUT /api/abac/docs/{id}` | 注解判定写权限（演示只判定，不落库） |
| `GET /api/abac/decision?id=&action=` | 返回完整判定轨迹，回答「为什么放行/拒绝」 |

`AuthorizationDemoDataInitializer`（独立 `ApplicationRunner`，表空才写入）：

| id | 标题 | owner | status | sensitivity |
| --- | --- | --- | --- | --- |
| 1 | alice 的草稿 | alice | draft | normal |
| 2 | 已发布公告 | admin | published | normal |
| 3 | 高敏财务报告 | admin | published | high |
| 4 | alice 的周报 | alice | published | normal |

## 3. 判定示例（预期行为）

| 请求 | 结果 | 命中策略 |
| --- | --- | --- |
| alice 读文档1（自己的草稿） | 200 | owner-access |
| auditor 读文档1 | 403 | 无策略适用，默认拒绝 |
| admin 读文档1 | 200 | admin-bypass |
| auditor 读文档2（已发布） | 200 | published-read |
| admin 在 22 点读文档3（高敏） | 403 | sensitive-work-hours（DENY 压过 admin ALLOW） |
| admin 在 10 点读文档3 | 200 | admin-bypass |

## 4. 验证

- 单元：`AbacPolicyEngineTest`（固定 hour，覆盖 DENY 短路、默认拒绝、管理员压不过环境 DENY 等 7 个用例）。
- 流程：`AuthorizationModelsFlowTest.abacOwnerAndPublishedPolicies`、`abacDecisionExplainsItself`（真实 JWT 登录 + 过滤链；刻意避开高敏文档的当前时刻分支，保证与运行时间无关）。

```text
mvn test -Dtest=AbacPolicyEngineTest,AuthorizationModelsFlowTest
```

手工验证：

```text
curl -X POST http://localhost:1235/api/auth/login -H "Content-Type: application/json" -d '{"username":"alice","password":"Reader@123"}'
curl http://localhost:1235/api/abac/docs/1 -H "Authorization: Bearer <alice-token>"   # 200
curl "http://localhost:1235/api/abac/decision?id=1&action=read" -H "Authorization: Bearer <auditor-token>"  # allowed=false + 轨迹
```

## 5. 未改动边界

- `MethodSecurityConfig`：仅构造器多注入一个 `ApplicationContext`、`createExpressionHandler()` 追加一行 `setApplicationContext`（步骤 6），角色继承与既有表达式行为不变。
- `DomainPermissionEvaluator` 的 user 分支、`SecurityUserDetailsService`、账号初始化器：原样。
- `apiChain` 既有规则与顺序：原样，仅追加一行新路径。
- 现有 `MethodDemoService` 的 `@PostAuthorize`/`@PreFilter` 演示：原样保留（它们是对象级属性判断的雏形，与本次独立策略引擎并存）。

## 6. 后续扩展方向

- 策略持久化：把 `AbacPolicy` 实现换成从库/配置中心加载的规则表，引擎与 PEP 不变。
- 更多环境属性：IP、设备、请求来源（`ClientIpResolver` 已有）。
- 与 ACL 组合：高敏资源先过 ABAC 环境策略，再过 ACL 条目（在 `AbacService` 里串联即可，两者互不侵入）。