package com.allst.springboot.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RBAC / ABAC / ACL 三模型集成的端到端验证。走真实 JWT 登录与过滤链，
 * 种子数据由 SecurityDataInitializer + AuthorizationDemoDataInitializer 写入。
 * <p>
 * ABAC 用例刻意避开高敏文档的「当前时刻」分支（那部分由 AbacPolicyEngineTest 用固定环境属性覆盖），
 * 保证本类用例与运行时间无关。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:security-authz;DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class AuthorizationModelsFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void rbacBaselineStillWorks() throws Exception {
        // 现有 RBAC 行为回归：URL hasAuthority + 方法注解 + 角色继承。
        String admin = login("admin", "Manage@123");
        String alice = login("alice", "Reader@123");
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/method/admin").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/method/admin").header("Authorization", "Bearer " + alice))
                .andExpect(status().isForbidden());
        // user 类型的 hasPermission 原逻辑保留：本人放行。
        JsonNode me = objectMapper.readTree(mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        long aliceId = me.path("data").path("id").asLong();
        mockMvc.perform(get("/api/method/user/" + aliceId).header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk());
    }

    @Test
    void abacOwnerAndPublishedPolicies() throws Exception {
        String admin = login("admin", "Manage@123");
        String alice = login("alice", "Reader@123");
        String auditor = login("auditor", "Audit@123");
        // 文档1：alice 的草稿（draft/normal）。属主策略放行 alice，其他人无策略适用 → 403。
        mockMvc.perform(get("/api/abac/docs/1").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.owner").value("alice"));
        mockMvc.perform(get("/api/abac/docs/1").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isForbidden());
        // 管理员策略放行任何操作。
        mockMvc.perform(get("/api/abac/docs/1").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        // 文档2：已发布公告（published）。发布可见性策略放行所有已登录用户。
        mockMvc.perform(get("/api/abac/docs/2").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isOk());
        // 写操作：属主可写自己的草稿；auditor 对别人的资源无 ALLOW → 403。
        mockMvc.perform(put("/api/abac/docs/1").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/abac/docs/2").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isForbidden());
        // 未登录 → 401。
        mockMvc.perform(get("/api/abac/docs/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void abacDecisionExplainsItself() throws Exception {
        String alice = login("alice", "Reader@123");
        mockMvc.perform(get("/api/abac/decision").param("id", "1").param("action", "read")
                        .header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.matchedPolicy").value("owner-access"))
                .andExpect(jsonPath("$.data.traces.length()").value(4));
        String auditor = login("auditor", "Audit@123");
        mockMvc.perform(get("/api/abac/decision").param("id", "1").param("action", "read")
                        .header("Authorization", "Bearer " + auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.reason").value("无策略适用，默认拒绝"));
    }

    @Test
    void aclEntriesDecideNotRoles() throws Exception {
        String admin = login("admin", "Manage@123");
        String alice = login("alice", "Reader@123");
        String auditor = login("auditor", "Audit@123");
        // 文档4（alice 的周报）：alice 有 user read 条目 → 放行。
        mockMvc.perform(get("/api/acl/docs/4").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk());
        // auditor 是 ROLE_AUDITOR 但没有条目 → 403。ACL 不认角色大小，只认条目。
        mockMvc.perform(get("/api/acl/docs/4").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isForbidden());
        // admin 命中 role=ROLE_ADMIN 的条目 → 放行。
        mockMvc.perform(get("/api/acl/docs/4").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        // 文档1：alice 无条目 → 403（对比 ABAC 属主策略放行，两模型判定依据不同）。
        mockMvc.perform(get("/api/acl/docs/1").header("Authorization", "Bearer " + alice))
                .andExpect(status().isForbidden());
        // 写条目：alice 对文档2 有 write 条目，对文档4 没有。
        mockMvc.perform(put("/api/acl/docs/2").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/acl/docs/4").header("Authorization", "Bearer " + alice))
                .andExpect(status().isForbidden());
    }

    @Test
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void aclGrantAndRevokeTakeEffectImmediately() throws Exception {
        // 本用例会增删 ACL 条目；方法结束后重建上下文与内存库，避免污染其他用例的判定前提。
        String admin = login("admin", "Manage@123");
        String auditor = login("auditor", "Audit@123");
        // 授予前 auditor 读文档4 → 403。
        mockMvc.perform(get("/api/acl/docs/4").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isForbidden());
        // 管理员授予条目；非管理员授予 → 403。
        String grant = "{\"objectType\":\"document\",\"objectId\":\"4\",\"principalType\":\"user\","
                + "\"principalId\":\"auditor\",\"permission\":\"read\"}";
        mockMvc.perform(post("/api/acl/grant").header("Authorization", "Bearer " + auditor)
                        .contentType(MediaType.APPLICATION_JSON).content(grant))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/acl/grant").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(grant))
                .andExpect(status().isOk());
        // 授予后立即生效，无需重新登录（判定实时查表）。
        mockMvc.perform(get("/api/acl/docs/4").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isOk());
        // 条目列表可见（管理员）。
        mockMvc.perform(get("/api/acl/entries").param("objectId", "4")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        // 撤销后恢复 403。
        mockMvc.perform(delete("/api/acl/revoke").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(grant))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/acl/docs/4").header("Authorization", "Bearer " + auditor))
                .andExpect(status().isForbidden());
    }

    @Test
    void modelsOverviewListsThreeModels() throws Exception {
        String alice = login("alice", "Reader@123");
        mockMvc.perform(get("/api/authz/models").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].model").value("RBAC"))
                .andExpect(jsonPath("$.data[1].model").value("ABAC"))
                .andExpect(jsonPath("$.data[2].model").value("ACL"));
        mockMvc.perform(get("/api/authz/models")).andExpect(status().isUnauthorized());
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        return data.get("accessToken").asText();
    }
}