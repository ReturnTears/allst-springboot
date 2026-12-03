package com.allst.springboot.security.abac.policy;

import com.allst.springboot.security.abac.AbacContext;
import com.allst.springboot.security.abac.AbacPolicy;
import org.springframework.stereotype.Component;

/**
 * 发布可见性策略：资源属性 status=published 时，任何已登录主体都可读。
 * 反过来，draft / archived 不命中本策略，只能靠属主策略或管理员策略放行。
 */
@Component
public class PublishedReadPolicy implements AbacPolicy {

    @Override
    public String name() {
        return "published-read";
    }

    @Override
    public Decision evaluate(AbacContext context) {
        if ("read".equals(context.getAction()) && "published".equals(context.resourceAttr(AbacContext.RESOURCE_STATUS))) {
            return Decision.ALLOW;
        }
        return Decision.ABSTAIN;
    }
}