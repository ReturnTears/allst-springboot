package com.allst.springboot.security.abac;

import lombok.Getter;

import java.util.List;

/**
 * 一次 ABAC 判定的结果。除了允许/拒绝，还带每条策略的评估轨迹，
 * 演示接口把它原样返回，方便回答「为什么放行/为什么拒绝」。
 */
@Getter
public class AbacDecision {

    private final boolean allowed;
    private final String reason;
    /** 放行时是命中的 ALLOW 策略名；拒绝时是第一条 DENY 策略名；无策略适用时为 null。 */
    private final String matchedPolicy;
    private final List<Trace> traces;

    private AbacDecision(boolean allowed, String reason, String matchedPolicy, List<Trace> traces) {
        this.allowed = allowed;
        this.reason = reason;
        this.matchedPolicy = matchedPolicy;
        this.traces = traces;
    }

    public static AbacDecision allow(String policyName, List<Trace> traces) {
        return new AbacDecision(true, "策略 " + policyName + " 允许", policyName, traces);
    }

    public static AbacDecision deny(String policyName, List<Trace> traces) {
        return new AbacDecision(false, "策略 " + policyName + " 拒绝", policyName, traces);
    }

    public static AbacDecision defaultDeny(List<Trace> traces) {
        return new AbacDecision(false, "无策略适用，默认拒绝", null, traces);
    }

    @Getter
    public static class Trace {

        private final String policy;
        private final String decision;
        private final String reason;

        public Trace(String policy, AbacPolicy.Decision decision, String reason) {
            this.policy = policy;
            this.decision = decision.name();
            this.reason = reason;
        }
    }
}