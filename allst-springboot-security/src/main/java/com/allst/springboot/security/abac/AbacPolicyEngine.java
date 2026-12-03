package com.allst.springboot.security.abac;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * ABAC 策略引擎（PDP）。收集容器里所有 {@link AbacPolicy}，按 deny-overrides 合并：
 * <ol>
 *   <li>任何一条 DENY → 拒绝，后面的策略不再评估；</li>
 *   <li>否则至少一条 ALLOW → 放行；</li>
 *   <li>全部 ABSTAIN → 默认拒绝。没有策略认领的请求不允许「顺手放行」。</li>
 * </ol>
 * 每条评估都记入轨迹，判定结果可解释、可回溯。新增策略只需再写一个 {@code @Component}，不改这里。
 */
@Component("abacEngine")
public class AbacPolicyEngine {

    private final List<AbacPolicy> policies;

    public AbacPolicyEngine(List<AbacPolicy> policies) {
        this.policies = policies;
    }

    public AbacDecision decide(AbacContext context) {
        List<AbacDecision.Trace> traces = new ArrayList<>();
        String allowPolicy = null;
        for (AbacPolicy policy : policies) {
            AbacPolicy.Decision decision = policy.evaluate(context);
            traces.add(new AbacDecision.Trace(policy.name(), decision, describe(policy, decision, context)));
            if (decision == AbacPolicy.Decision.DENY) {
                return AbacDecision.deny(policy.name(), traces);
            }
            if (decision == AbacPolicy.Decision.ALLOW && allowPolicy == null) {
                allowPolicy = policy.name();
            }
        }
        if (allowPolicy != null) {
            return AbacDecision.allow(allowPolicy, traces);
        }
        return AbacDecision.defaultDeny(traces);
    }

    private String describe(AbacPolicy policy, AbacPolicy.Decision decision, AbacContext context) {
        switch (decision) {
            case ALLOW:
                return "属性满足策略条件";
            case DENY:
                return "属性触发拒绝条件";
            default:
                return "策略不适用于 " + context.resourceAttr(AbacContext.RESOURCE_TYPE) + ":" + context.getAction();
        }
    }
}