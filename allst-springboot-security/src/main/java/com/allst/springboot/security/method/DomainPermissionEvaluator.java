package com.allst.springboot.security.method;

import com.allst.springboot.security.acl.AclService;
import com.allst.springboot.security.user.SecurityUser;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.io.Serializable;

/**
 * {@code hasPermission} 的判断。URL 上的 hasAuthority 不走这里。
 * 本人访问自己的用户编号时放行，这样没有 user:read 的人仍能看自己的资料。
 * <p>
 * user 类型走原有的「本人放行 + 权限码」逻辑，保持不动；
 * 其他资源类型委托 {@link AclService} 按 sec_acl_entry 条目判定，没有条目仍然拒绝，
 * 不会出现「新写的类型因为没人处理而被默认允许」。见 docs/12-acl-integration.md。
 */
@Component
public class DomainPermissionEvaluator implements PermissionEvaluator {

    private final AclService acl;

    /**
     * 必须 @Lazy：AclService 的管理方法带 @PreAuthorize，而本评估器又被 MethodSecurityConfig 依赖。
     * 直接注入会让 AclService 在安全基础设施就绪前被提前实例化（日志：not eligible for auto-proxying），
     * 它自己的 @PreAuthorize 从此失效。延迟代理把真正的取 bean 推迟到第一次判定，代理链完整。
     */
    public DomainPermissionEvaluator(@org.springframework.context.annotation.Lazy AclService acl) {
        this.acl = acl;
    }

    /**
     * 对象重载。原实现只查裸权限码（如 read），与 ACL 的「对象+操作」语义不符，
     * 且模块内没有任何表达式使用这个重载。统一委托 ACL：对象是 SecDocument 时按 document 条目判定，
     * 其他对象类型无条目仍拒绝。见 docs/12-acl-integration.md。
     */
    @Override
    public boolean hasPermission(Authentication authentication, Object targetDomainObject, Object permission) {
        if (targetDomainObject instanceof com.allst.springboot.domain.entity.SecDocument) {
            com.allst.springboot.domain.entity.SecDocument document =
                    (com.allst.springboot.domain.entity.SecDocument) targetDomainObject;
            return acl.hasPermission(authentication, "document", document.getId(), String.valueOf(permission));
        }
        return false;
    }

    @Override
    public boolean hasPermission(Authentication authentication, Serializable targetId, String targetType, Object permission) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if ("user".equals(targetType)) {
            if (isSelf(authentication, targetId)) {
                return true;
            }
            return hasAuthority(authentication, targetType + ":" + permission);
        }
        // 非 user 类型交给 ACL：有条目才放行，无条目默认拒绝。
        return acl.hasPermission(authentication, targetType, targetId, String.valueOf(permission));
    }

    private boolean isSelf(Authentication authentication, Serializable targetId) {
        if (!(authentication.getPrincipal() instanceof SecurityUser) || targetId == null) {
            return false;
        }
        return String.valueOf(((SecurityUser) authentication.getPrincipal()).getId()).equals(String.valueOf(targetId));
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority granted : authentication.getAuthorities()) {
            if (granted.getAuthority().equals(authority)) {
                return true;
            }
        }
        return false;
    }
}
