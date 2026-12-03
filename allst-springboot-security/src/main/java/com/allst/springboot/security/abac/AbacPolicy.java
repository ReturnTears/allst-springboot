package com.allst.springboot.security.abac;

/**
 * ABAC 策略接口。实现类标 {@code @Component} 即被 {@link AbacPolicyEngine} 自动收集，
 * 与模块既有的扩展点风格一致（参照 security/auth 的 LoginGuard、security/jwt 的 TokenCustomizer）。
 * <p>
 * 三态判定：ALLOW 允许、DENY 拒绝、ABSTAIN 不适用（交给其他策略）。
 * 引擎按 deny-overrides 合并：任何一条 DENY 即拒绝；至少一条 ALLOW 才放行；全部 ABSTAIN 默认拒绝。
 */
public interface AbacPolicy {

    /** 策略名，出现在判定结果的 matchedPolicy 里，便于回溯是哪条策略放行的。 */
    String name();

    Decision evaluate(AbacContext context);

    enum Decision {
        ALLOW, DENY, ABSTAIN
    }
}