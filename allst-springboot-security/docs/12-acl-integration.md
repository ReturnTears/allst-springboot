# ACL 集成步骤记录

> 三种权限管理方式集成记录之一。RBAC 见 [10-rbac-integration.md](10-rbac-integration.md)，ABAC 见 [11-abac-integration.md](11-abac-integration.md)。
> 技术栈：Spring Boot 2.6.5 / Spring Security 5.6 / Java 11 / Spring Data JPA。本次为**增量集成**：复用既有 `PermissionEvaluator` 扩展点，`user` 类型原逻辑一字未动。

## 0. 设计目标

ACL（访问控制列表，对象级授权）：判定依据是**授权条目**——「某主体（用户/角色）对某对象（类型+标识）拥有某操作」。
没有条目就拒绝，不做属主推断、不看角色继承。与 RBAC 的关键差异：`ROLE_AUDITOR` 再「大」，没有条目照样 403；与 ABAC 的关键差异：同一篇草稿，ABAC 属主策略放行 alice，ACL 无条目则拒绝 alice。

Spring Security 没有内置 ACL 模块（spring-security-acl 是另一套重依赖），本集成用**一张条目表 + 既有 `hasPermission` 表达式**实现同等语义，不引入新依赖。

## 1. 挂载点：为什么改 DomainPermissionEvaluator 是安全的

既有 `security/method/DomainPermissionEvaluator` 已同时注入 Web 与 Method 两个 ExpressionHandler（`MethodSecurityConfig`），是模块预留的扩展点。原逻辑：

- `targetType == "user"`：本人放行，否则看 `user:权限` 码；
- **其他类型：一律拒绝**（注释原话：避免新写的类型因为没人处理而被默认允许）。

本次只把「其他类型一律拒绝」改为「其他类型委托 `AclService` 查条目，**无条目仍拒绝**」：

- `user` 分支逐字保留，现有 `hasPermission(#userId,'user','read')` 行为不变；
- 默认拒绝的安全语义不变，只是拒绝前多了一次查表；
- 构造器新增 `AclService` 参数，**必须标 `@Lazy`**（见下方「集成时踩到的坑」）；现有测试没有直接 new 这个类，无编译影响。

### 集成时踩到的坑（回溯重点）

1. **循环依赖导致安全注解失效**：`AclService` 的管理方法带 `@PreAuthorize`，而评估器被 `MethodSecurityConfig` 依赖。
   直接构造注入会让 `AclService` 在安全基础设施就绪前被提前实例化（启动日志：`Bean 'aclService' ... not eligible for auto-proxying`），
   它自己的 `@PreAuthorize("hasRole('ADMIN')")` 从此不生效——实测非管理员也能授予条目。
   修复：评估器构造参数标 `@Lazy`，注入延迟代理，第一次判定时才取真实 bean，代理链完整。
2. **对象重载也要委托**：`hasPermission(auth, targetDomainObject, permission)` 原实现只查裸权限码（如 `read`），
   与「对象+操作」语义不符。模块内原本没有表达式使用这个重载，现统一改为：对象是 `SecDocument` 时按 document 条目判定，其他对象拒绝。
3. **增量编译产物可能不一致**：改动评估器后出现过 `NoClassDefFoundError`，`mvn clean test` 后消失。回溯时若遇类加载异常先 clean。

## 2. 新增/修改文件清单

```
新增 domain/entity/SecAclEntry.java            ACL 条目实体（表 sec_acl_entry）
新增 domain/repo/SecAclEntryRepository.java    按对象查条目 / 存在性 / 删除
新增 security/acl/AclService.java              判定 + 授予/撤销/列表（管理操作 @PreAuthorize hasRole('ADMIN')）
新增 security/acl/AclDemoService.java          hasPermission(#id,'document','read'/'write') 注解演示
新增 web/AclDemoController.java                /api/acl/** 演示入口
新增 web/dto/AclGrantRequest.java              授予/撤销请求体（@NotBlank 校验）
修改 security/method/DomainPermissionEvaluator.java  未知类型分支委托 ACL + 对象重载委托 + @Lazy 注入（见上）
修改 config/WebSecurityConfig.java             apiChain 追加 /api/acl/** 已登录规则（与 ABAC 同一行）
修改 resources/db/schema-mysql.sql             追加 sec_acl_entry 参考 DDL
新增 bootstrap/AuthorizationDemoDataInitializer.java  条目种子（与 ABAC 共用初始化器）
```

## 3. 数据模型

`sec_acl_entry`，一行 = 一条授权：

| 字段 | 说明 |
| --- | --- |
| object_type | 资源类型，如 `document`，对应 hasPermission 的 targetType |
| object_id | 资源标识（字符串存放，兼容 Long 主键） |
| principal_type | `user`（按用户名）/ `role`（按角色码） |
| principal_id | user 时为用户名；role 时为角色码（如 ROLE_ADMIN） |
| permission | `read` / `write` / `delete` / `grant` |

唯一约束 `(object_type, object_id, principal_type, principal_id, permission)` 防重复授予；索引 `(object_type, object_id)` 支撑判定查询。

种子条目（表空才写入）：

| 对象 | 主体 | 权限 | 用途 |
| --- | --- | --- | --- |
| document:4 | user:alice | read | 用户条目示例 |
| document:2 | user:alice | write | 写条目示例 |
| document:1~4 | role:ROLE_ADMIN | read | 角色条目示例（管理员放行的依据就是这些条目） |

## 4. 集成步骤（可以此顺序重放）

### 步骤 1：建条目表与实体

`SecAclEntry` + `SecAclEntryRepository`（`findByObjectTypeAndObjectId` 等派生查询）。`ddl-auto: update` 自动建表，`schema-mysql.sql` 同步追加。

### 步骤 2：实现判定服务

`AclService.hasPermission(authentication, objectType, objectId, permission)`：
1. 未认证/参数缺失 → false；
2. 取当前用户名（`SecurityUser` 优先，兜底 `authentication.getName()`）；
3. 查该对象全部条目，逐条比对：权限码相等，且「user 条目 principalId == 用户名」或「role 条目 principalId 在当前权限列表里」→ true；
4. 无匹配 → false。

判定**实时查表**：授予/撤销立即生效，无需重新登录（对比 RBAC 权限摊平在登录时、改角色需重新登录才生效）。
方法标 `@Transactional(readOnly = true)`，遵守模块「open-in-view: false，安全代码显式事务」的约定。

### 步骤 3：委托进既有评估器

`DomainPermissionEvaluator.hasPermission(auth, targetId, targetType, permission)`：

```java
if ("user".equals(targetType)) { /* 原逻辑：本人放行 + 权限码，逐字保留 */ }
return acl.hasPermission(authentication, targetType, targetId, String.valueOf(permission));
```

此后 URL 表达式与方法注解里的 `hasPermission(#id, 'document', 'read')` 都自动走 ACL，**不需要新增任何 ExpressionHandler 配置**。

### 步骤 4：注解演示服务

`AclDemoService`（写法对齐既有 `MethodDemoService.readUser`）：

```java
@PreAuthorize("hasPermission(#id, 'document', 'read')")
public DocumentView read(Long id) { ... }

@PreAuthorize("hasPermission(#id, 'document', 'write')")
public DocumentView write(Long id) { ... }
```

### 步骤 5：管理通道（授予/撤销/列表）

`AclService.grant/revoke/listEntries` 标 `@PreAuthorize("hasRole('ADMIN')")`：
- grant 校验 principal 真实存在（查 `SecUserRepository`/`SecRoleRepository`）、permission 在白名单；重复授予幂等；
- revoke 条目不存在按业务错误 400 返回，避免调用方误以为撤销成功；
- 业务侧若要「对象授权人自行分发」，可另写 `@PreAuthorize("hasPermission(#objectId, #objectType, 'grant')")` 的服务方法，判定链路已支持 grant 权限码。

### 步骤 6：登记 URL 规则与演示接口

apiChain 追加 `.antMatchers("/api/abac/**", "/api/acl/**", "/api/authz/**").authenticated()`（与 ABAC 同一行）。

| 接口 | 说明 |
| --- | --- |
| `GET /api/acl/docs/{id}` | 有 read 条目才放行 |
| `PUT /api/acl/docs/{id}` | 有 write 条目才放行 |
| `GET /api/acl/entries?objectType=document&objectId=4` | 条目列表（管理员） |
| `POST /api/acl/grant` | 授予（管理员，幂等） |
| `DELETE /api/acl/revoke` | 撤销（管理员，请求体同 grant） |

## 5. 判定示例（预期行为）

| 请求 | 结果 | 依据 |
| --- | --- | --- |
| alice 读文档4 | 200 | user:alice read 条目 |
| auditor 读文档4 | 403 | 无条目（ROLE_AUDITOR 不顶用） |
| admin 读文档4 | 200 | role:ROLE_ADMIN read 条目 |
| alice 读文档1 | 403 | 无条目（对比 ABAC 属主策略放行） |
| alice 写文档2 | 200 | user:alice write 条目 |
| admin 授予 auditor 读文档4 后，auditor 再读 | 200 | 实时查表，立即生效 |
| 撤销后 auditor 再读 | 403 | 条目已删 |

## 6. 验证

- 流程：`AuthorizationModelsFlowTest.aclEntriesDecideNotRoles`、`aclGrantAndRevokeTakeEffectImmediately`（真实 JWT 登录 + 过滤链 + 授予/撤销闭环）。
- 回归：`rbacBaselineStillWorks` 里 `GET /api/method/user/{aliceId}` 验证 user 类型 hasPermission 本人放行原逻辑未变。

```text
mvn test -Dtest=AuthorizationModelsFlowTest
```

手工验证：

```text
curl http://localhost:1235/api/acl/docs/4 -H "Authorization: Bearer <alice-token>"    # 200
curl http://localhost:1235/api/acl/docs/4 -H "Authorization: Bearer <auditor-token>"  # 403
curl -X POST http://localhost:1235/api/acl/grant -H "Authorization: Bearer <admin-token>" -H "Content-Type: application/json" \
  -d '{"objectType":"document","objectId":"4","principalType":"user","principalId":"auditor","permission":"read"}'
```

## 7. 未改动边界

- `DomainPermissionEvaluator` 的 user 分支（带标识重载）、双方法签名、`hasAuthority`/`isSelf` 私有方法：原样。对象重载原为裸权限码查询且无调用方，改为委托 ACL（见「踩到的坑」第 2 条）。
- `MethodSecurityConfig` 的 ExpressionHandler 注册链路：ACL 委托对其完全透明；该类唯一改动是 ABAC 集成补的一行 bean 解析器（见 11 文档步骤 6），与 ACL 无关。
- 现有 `MethodDemoService.readUser` 及其测试：原样，行为不变。
- 账号/角色/权限五表与种子：原样。

## 8. 已知取舍

- 条目按「对象」整查后内存比对：演示规模足够；对象条目极多时可改为按主体+权限的派生查询。
- 未引入 spring-security-acl 的 SID/权限位图/继承树：那套适合企业级海量对象，本模块以可读性优先。
- role 条目匹配的是登录时摊平的权限列表：给某用户新挂角色后，role 条目要等其重新登录才命中（user 条目不受影响）。