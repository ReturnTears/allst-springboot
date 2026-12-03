package com.allst.springboot.web;

import com.allst.springboot.common.api.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * RBAC / ABAC / ACL 三种授权模型的总览入口，已登录即可访问。
 * 返回各模型的判定依据、挂载点、演示接口与文档位置，方便前端或调用方按图索骥。
 * 详细集成步骤见 docs/10-rbac-integration.md、11-abac-integration.md、12-acl-integration.md。
 */
@RestController
@RequestMapping("/api/authz")
public class AuthorizationModelController {

    @GetMapping("/models")
    public ApiResult<List<Map<String, Object>>> models() {
        return ApiResult.ok(List.of(
                Map.of(
                        "model", "RBAC",
                        "name", "基于角色的访问控制",
                        "basis", "用户 → 角色 → 权限码，登录时摊平为 GrantedAuthority",
                        "mount", "WebSecurityConfig apiChain 的 hasAuthority + 方法 @PreAuthorize + RoleHierarchy 角色继承",
                        "tables", List.of("sec_user", "sec_role", "sec_permission", "sec_user_role", "sec_role_permission"),
                        "demo", List.of("/api/users", "/api/method/admin", "/api/method/read"),
                        "doc", "docs/10-rbac-integration.md"),
                Map.of(
                        "model", "ABAC",
                        "name", "基于属性的访问控制",
                        "basis", "主体 / 资源 / 环境属性 + 操作，策略引擎 deny-overrides 合并",
                        "mount", "security/abac 策略引擎，@PreAuthorize(\"@abac.canRead(authentication, #id)\")",
                        "tables", List.of("sec_document"),
                        "demo", List.of("/api/abac/docs/{id}", "/api/abac/decision?id=1&action=read"),
                        "doc", "docs/11-abac-integration.md"),
                Map.of(
                        "model", "ACL",
                        "name", "访问控制列表（对象级授权）",
                        "basis", "sec_acl_entry 条目：主体(user/role) × 对象(type+id) × 操作，有条目才放行",
                        "mount", "DomainPermissionEvaluator 非 user 类型委托 AclService，hasPermission(#id, 'document', 'read')",
                        "tables", List.of("sec_acl_entry"),
                        "demo", List.of("/api/acl/docs/{id}", "/api/acl/grant", "/api/acl/entries?objectId=4"),
                        "doc", "docs/12-acl-integration.md")));
    }
}