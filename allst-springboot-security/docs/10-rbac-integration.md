# RBAC 集成步骤记录

> 三种权限管理方式集成记录之一。ABAC 见 [11-abac-integration.md](11-abac-integration.md)，ACL 见 [12-acl-integration.md](12-acl-integration.md)。
> 技术栈：Spring Boot 2.6.5 / Spring Security 5.6 / Java 11 / Spring Data JPA。

## 0. 结论与现状

**RBAC（基于角色的访问控制）在本模块已是完整实现，本次集成未改动其任何核心逻辑**，仅做梳理记录，并新增 `/api/authz/models` 总览接口把三种模型并列展示。

判定模型：`用户 → 角色 → 权限码`。登录时把权限摊平成 `GrantedAuthority` 列表，URL 规则用 `hasAuthority('权限码')` / `hasRole('角色')`，方法注解用 `@PreAuthorize`，角色继承由 `RoleHierarchy` 提供。

## 1. 数据模型（已存在，未改动）

五张表，见 `src/main/resources/db/schema-mysql.sql`：

| 表 | 职责 | 关键字段 |
| --- | --- | --- |
| `sec_user` | 账号 | username、password(BCrypt)、enabled、锁定/有效期字段 |
| `sec_role` | 角色 | code（如 ROLE_ADMIN）、name |
| `sec_permission` | 权限码 | code（如 user:read）、name |
| `sec_user_role` | 用户-角色关联 | user_id、role_id 联合主键 |
| `sec_role_permission` | 角色-权限关联 | role_id、permission_id 联合主键 |

JPA 映射：`SecUser.roles` 与 `SecRole.permissions` 都是 `@ManyToMany(fetch = LAZY)` + `@JoinTable`。
**懒加载集合必须在事务内摊平**，否则抛 `LazyInitializationException`——这是 `SecurityUsers.authorities()` 注释里强调的约束。

## 2. 集成链路回溯（现有代码，按调用顺序）

以 `GET /api/users` 为例：

```
JwtAuthenticationFilter          解析 Bearer 令牌 → loadUserByUsername → 权限放进 SecurityContext
  → WebSecurityConfig.apiChain   .antMatchers(GET, "/api/users/**").hasAuthority("user:read")，没有就 403
  → UserController.list          薄转发，不写权限判断
  → UserAdminService.list        @PreAuthorize("hasAuthority('user:read')") 方法层再校验一次
```

各环节对应代码：

1. **权限摊平**：`security/user/SecurityUsers.authorities(SecUser)`
   遍历 `user.getRoles()` → 每个 `role.getCode()`（ROLE_*）与 `role.getPermissions()` 的权限码，一起放进同一个列表。
   `hasRole('ADMIN')` 认 `ROLE_ADMIN`，`hasAuthority('user:read')` 认权限码，两边同源。
2. **认证入口**：`security/user/SecurityUserDetailsService`（`@Transactional`）
   查库 → 到期自动解锁 → 构造 `SecurityUser`（权限在构造时已摊平，之后不再碰实体）。
3. **URL 授权**：`config/WebSecurityConfig.apiChain`（`@Order(1)`，`/api/**`，STATELESS）
   `/api/users` GET 要 `user:read`，POST/PUT 要 `user:write`；`/api/audit/**` 要 `audit:read`。
4. **方法授权**：`config/MethodSecurityConfig`
   `@EnableGlobalMethodSecurity(prePostEnabled/securedEnabled/jsr250Enabled)`，
   `createExpressionHandler()` 注入 `RoleHierarchy` 与 `PermissionEvaluator`。
5. **角色继承**：`MethodSecurityConfig.roleHierarchy()`
   `ROLE_ADMIN > ROLE_AUDITOR`、`ROLE_ADMIN > ROLE_USER`。
   注意：继承只对 SpEL 表达式（hasRole）生效，`@Secured` / `@RolesAllowed` 不吃继承——`MethodDemoService` 故意保留了这个差异演示。
6. **双层防护的理由**：`UserAdminService` 类注释——URL 规则拦不住进程内其他服务的直接调用，所以方法上再写一次。

## 3. 种子数据（已存在，未改动）

`bootstrap/SecurityDataInitializer`（空库才写入）：

| 账号 | 口令 | 角色 | 权限 |
| --- | --- | --- | --- |
| admin | Manage@123 | ROLE_ADMIN | user:read/write、profile:write、audit:read、session:read |
| alice | Reader@123 | ROLE_USER | user:read、profile:write |
| auditor | Audit@123 | ROLE_AUDITOR | user:read、audit:read |

## 4. 本次新增（纯增量）

| 新增 | 说明 |
| --- | --- |
| `web/AuthorizationModelController` | `GET /api/authz/models` 返回三模型对照（判定依据/挂载点/表/演示接口/文档） |
| `WebSecurityConfig.apiChain` 一行规则 | `/api/authz/**` 只要求已登录，插在既有规则之后，不影响任何现有匹配 |
| 本文档 | 集成步骤回溯记录 |

## 5. 验证

- 现有用例：`SecurityFlowTest.jwtLoginThenCallProtectedApi`、`authorizationSeparatesAuditorAndUser`、`methodSecurityHonorsExpressionsAndIgnoresHierarchyForJsr250`。
- 新增回归：`AuthorizationModelsFlowTest.rbacBaselineStillWorks`（URL 权限、方法注解、user 类型 hasPermission 本人放行均保持原行为）。

手工验证（默认 H2 启动后）：

```text
# 登录拿令牌
curl -X POST http://localhost:1235/api/auth/login -H "Content-Type: application/json" -d '{"username":"alice","password":"Reader@123"}'
# alice 有 user:read → 200
curl http://localhost:1235/api/users -H "Authorization: Bearer <token>"
# alice 无 audit:read → 403
curl http://localhost:1235/api/audit/logins -H "Authorization: Bearer <token>"
# 三模型总览
curl http://localhost:1235/api/authz/models -H "Authorization: Bearer <token>"
```

## 6. 未改动边界

- 五张 RBAC 表结构、实体映射、种子账号/角色/权限：原样。
- `SecurityUserDetailsService`、`SecurityUsers`、`UserAdminService`、`MethodSecurityConfig`、角色继承配置：原样。
- `apiChain` 既有授权规则与顺序：原样，仅在 `/api/method/**` 之后追加新演示路径。