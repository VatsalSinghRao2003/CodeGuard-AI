package com.codeguard.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiAssistantContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void allAiAssistantEndpointsMatchFrontendContract() throws Exception {
        // Register isolated test user
        String registerBody = objectMapper.writeValueAsString(Map.of(
                "email", "ai-qa@codeguard.test",
                "password", "StrongPass123!",
                "fullName", "AI QA Tester",
                "organizationName", "AI QA Org"
        ));
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode auth = objectMapper.readTree(reg.getResponse().getContentAsString());
        String token = auth.get("accessToken").asText();

        // 1. GET /api/v1/ai/status
        mockMvc.perform(get("/api/v1/ai/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED_NO_AI"))
                .andExpect(jsonPath("$.localOnly").value(true));

        // 2. POST /api/v1/ai/qa (without organizationId — auto-resolved)
        mockMvc.perform(post("/api/v1/ai/qa")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "question", "Where are SQL queries or security issues?",
                                "limit", 6
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").isNotEmpty())
                .andExpect(jsonPath("$.retrievalMode").value("LEXICAL_FALLBACK"));

        // 3. POST /api/v1/ai/explain
        mockMvc.perform(post("/api/v1/ai/explain")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "codeSnippet", "String sql = \"SELECT * FROM users WHERE name = '\" + name + \"'\";",
                                "language", "java",
                                "title", "SQL injection risk"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.explanation").isNotEmpty());

        // 4. POST /api/v1/ai/fix-suggestion
        mockMvc.perform(post("/api/v1/ai/fix-suggestion")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "codeSnippet", "String sql = \"SELECT * FROM users WHERE name = '\" + name + \"'\";",
                                "language", "java",
                                "title", "SQL injection risk"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestion").isNotEmpty())
                .andExpect(jsonPath("$.autoApplied").value(false))
                .andExpect(jsonPath("$.requiresHumanReview").value(true));

        // 5. POST /api/v1/ai/generate-tests
        mockMvc.perform(post("/api/v1/ai/generate-tests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "codeSnippet", "public int add(int a, int b) { return a + b; }",
                                "language", "java",
                                "framework", "junit5"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedTests").isNotEmpty())
                .andExpect(jsonPath("$.autoApplied").value(false));

        // 6. POST /api/v1/ai/search (without organizationId — auto-resolved)
        mockMvc.perform(post("/api/v1/ai/search")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "query", "security",
                                "limit", 12
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("LEXICAL_FALLBACK"))
                .andExpect(jsonPath("$.hits").isArray());
    }
}
