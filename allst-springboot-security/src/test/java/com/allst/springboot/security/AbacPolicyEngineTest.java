package com.allst.springboot.security;

import com.allst.springboot.domain.entity.SecDocument;
import com.allst.springboot.security.abac.AbacDecision;
import com.allst.springboot.security.abac.AbacPolicyEngine;
import com.allst.springboot.security.abac.AbacService;
import com.allst.springboot.security.abac.policy.AdminBypassPolicy;
import com.allst.springboot.security.abac.policy.OwnerPolicy;
import com.allst.springboot.security.abac.policy.PublishedReadPolicy;
import com.allst.springboot.security.abac.policy.SensitiveWorkHoursPolicy;
import com.allst.springboot.security.user.SecurityUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ABAC 策略引擎单元测试。直接构造主体/资源/环境属性，不查库、不读真实时钟，
 * 高敏资源的工作时间 DENY 分支在这里用固定 hour 覆盖，流程测试因此可以与运行时刻无关。
 */
class AbacPolicyEngineTest {

    private final AbacService abac = new AbacService(null, new AbacPolicyEngine(List.of(
            new AdminBypassPolicy(), new OwnerPolicy(), new PublishedReadPolicy(), new SensitiveWorkHoursPolicy())));

    private Authentication auth(String username, String... authorities) {
        SecurityUser user = new SecurityUser(1L, username, null, username, true, true, true, false,
                List.of(java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new)
                        .toArray(SimpleGrantedAuthority[]::new)));
        return new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
    }

    private SecDocument doc(String owner, String status, String sensitivity) {
        SecDocument document = new SecDocument();
        document.setOwner(owner);
        document.setStatus(status);
        document.setSensitivity(sensitivity);
        return document;
    }

    @Test
    void adminBypassAllowsAnyAction() {
        AbacDecision decision = abac.decide(auth("admin", "ROLE_ADMIN"), doc("alice", "draft", "normal"), "write", 3);
        assertTrue(decision.isAllowed());
        assertEquals("admin-bypass", decision.getMatchedPolicy());
    }

    @Test
    void ownerCanReadAndWriteOwnDraft() {
        AbacDecision read = abac.decide(auth("alice", "ROLE_USER"), doc("alice", "draft", "normal"), "read", 10);
        assertTrue(read.isAllowed());
        assertEquals("owner-access", read.getMatchedPolicy());
        AbacDecision write = abac.decide(auth("alice", "ROLE_USER"), doc("alice", "draft", "normal"), "write", 10);
        assertTrue(write.isAllowed());
    }

    @Test
    void strangerGetsDefaultDenyOnDraft() {
        AbacDecision decision = abac.decide(auth("auditor", "ROLE_AUDITOR"), doc("alice", "draft", "normal"), "read", 10);
        assertFalse(decision.isAllowed());
        assertEquals("无策略适用，默认拒绝", decision.getReason());
        assertEquals(4, decision.getTraces().size());
    }

    @Test
    void publishedReadableByAnyone() {
        AbacDecision decision = abac.decide(auth("auditor", "ROLE_AUDITOR"), doc("admin", "published", "normal"), "read", 10);
        assertTrue(decision.isAllowed());
        assertEquals("published-read", decision.getMatchedPolicy());
    }

    @Test
    void sensitiveDeniedOutsideWorkHoursEvenForAdmin() {
        // deny-overrides：管理员策略 ALLOW 也压不过环境 DENY。
        AbacDecision night = abac.decide(auth("admin", "ROLE_ADMIN"), doc("admin", "published", "high"), "read", 22);
        assertFalse(night.isAllowed());
        assertEquals("sensitive-work-hours", night.getMatchedPolicy());
        AbacDecision early = abac.decide(auth("alice", "ROLE_USER"), doc("alice", "published", "high"), "read", 8);
        assertFalse(early.isAllowed());
    }

    @Test
    void sensitiveAllowedInsideWorkHours() {
        AbacDecision decision = abac.decide(auth("admin", "ROLE_ADMIN"), doc("admin", "published", "high"), "read", 10);
        assertTrue(decision.isAllowed());
        assertEquals("admin-bypass", decision.getMatchedPolicy());
        // published 的高敏资源工作时间内对任何已登录用户可读（发布可见性策略），环境策略只约束时间不约束人。
        AbacDecision stranger = abac.decide(auth("alice", "ROLE_USER"), doc("admin", "published", "high"), "read", 10);
        assertTrue(stranger.isAllowed());
        assertEquals("published-read", stranger.getMatchedPolicy());
        // 未发布的高敏资源：非属主非管理员，工作时间内也没有 ALLOW 策略 → 默认拒绝。
        AbacDecision draft = abac.decide(auth("alice", "ROLE_USER"), doc("admin", "draft", "high"), "read", 10);
        assertFalse(draft.isAllowed());
        // 属主读自己的高敏资源：工作时间内属主策略放行（环境 DENY 只在工作时间外触发）。
        AbacDecision owner = abac.decide(auth("alice", "ROLE_USER"), doc("alice", "published", "high"), "read", 10);
        assertTrue(owner.isAllowed());
        assertEquals("owner-access", owner.getMatchedPolicy());
    }

    @Test
    void unauthenticatedAlwaysDenied() {
        AbacDecision decision = abac.decide(null, doc("admin", "published", "normal"), "read", 10);
        assertFalse(decision.isAllowed());
    }
}