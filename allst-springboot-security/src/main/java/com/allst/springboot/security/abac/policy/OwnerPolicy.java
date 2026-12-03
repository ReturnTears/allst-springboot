package com.allst.springboot.security.abac.policy;

import com.allst.springboot.security.abac.AbacContext;
import com.allst.springboot.security.abac.AbacPolicy;
import org.springframework.stereotype.Component;

/**
 * 属主策略：资源属性 owner 与主体属性 username 相同 → 放行读和写。
 * 「自己的东西自己能动」由属性比对得出，不需要给每个用户发一条角色或 ACL 记录。
 */
@Component
public class OwnerPolicy implements AbacPolicy {

    @Override
    public String name() {
        return "owner-access";
    }

    @Override
    public Decision evaluate(AbacContext context) {
        Object owner = context.resourceAttr(AbacContext.RESOURCE_OWNER);
        Object username = context.subjectAttr(AbacContext.SUBJECT_USERNAME);
        boolean isOwner = owner != null && owner.equals(username);
        boolean readOrWrite = "read".equals(context.getAction()) || "write".equals(context.getAction());
        if (isOwner && readOrWrite) {
            return Decision.ALLOW;
        }
        return Decision.ABSTAIN;
    }
}