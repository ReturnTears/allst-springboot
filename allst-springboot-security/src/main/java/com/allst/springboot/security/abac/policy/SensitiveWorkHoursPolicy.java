package com.allst.springboot.security.abac.policy;

import com.allst.springboot.security.abac.AbacContext;
import com.allst.springboot.security.abac.AbacPolicy;
import org.springframework.stereotype.Component;

/**
 * 高敏资源工作时间策略（DENY 型）：资源属性 sensitivity=high 且环境属性 hour 不在 [9,18) → 拒绝。
 * <p>
 * deny-overrides 合并下，DENY 优先于其他策略的 ALLOW：管理员、属主在非工作时间也读不了高敏资源。
 * 这是 ABAC 与 RBAC 的关键差异——角色再大，环境属性不满足照样拒绝。
 * hour 取自请求时刻（Asia/Shanghai），单元测试直接构造环境属性，不依赖真实时钟。
 */
@Component
public class SensitiveWorkHoursPolicy implements AbacPolicy {

    @Override
    public String name() {
        return "sensitive-work-hours";
    }

    @Override
    public Decision evaluate(AbacContext context) {
        if (!"high".equals(context.resourceAttr(AbacContext.RESOURCE_SENSITIVITY))) {
            return Decision.ABSTAIN;
        }
        Object hour = context.environmentAttr(AbacContext.ENVIRONMENT_HOUR);
        if (!(hour instanceof Number)) {
            // 环境属性缺失按不满足处理，宁可拒绝也不放行。
            return Decision.DENY;
        }
        int h = ((Number) hour).intValue();
        if (h < 9 || h >= 18) {
            return Decision.DENY;
        }
        return Decision.ABSTAIN;
    }
}