package com.allst.springboot.security.abac.policy;

import com.allst.springboot.security.abac.AbacContext;
import com.allst.springboot.security.abac.AbacPolicy;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * 管理员策略：主体属性里带 ROLE_ADMIN 就放行任何操作。
 * 角色码来自登录时摊平的权限列表，与 hasRole('ADMIN') 同源；这里不查角色继承表，
 * 继承逻辑仍归 MethodSecurityConfig 的 RoleHierarchy 管，ABAC 只消费属性。
 */
@Component
public class AdminBypassPolicy implements AbacPolicy {

    @Override
    public String name() {
        return "admin-bypass";
    }

    @Override
    public Decision evaluate(AbacContext context) {
        Object authorities = context.subjectAttr(AbacContext.SUBJECT_AUTHORITIES);
        if (authorities instanceof Collection && ((Collection<?>) authorities).contains("ROLE_ADMIN")) {
            return Decision.ALLOW;
        }
        return Decision.ABSTAIN;
    }
}