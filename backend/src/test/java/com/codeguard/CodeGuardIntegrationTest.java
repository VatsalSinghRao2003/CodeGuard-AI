package com.codeguard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CodeGuardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullWorkflowAuthReviewZipSecurityTenantIsolationAndReports() throws Exception {
        // 1. Register User A
        String registerA = objectMapper.writeValueAsString(Map.of(
                "email", "alice@codeguard.test",
                "password", "StrongPass123!",
                "fullName", "Alice Architect",
                "organizationName", "Alice Engineering"
        ));
        MvcResult regResA = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode authA = objectMapper.readTree(regResA.getResponse().getContentAsString());
        String tokenA = authA.get("accessToken").asText();

        // 2. Verify /auth/me
        MvcResult meRes = mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode meJson = objectMapper.readTree(meRes.getResponse().getContentAsString());
        String orgIdA = meJson.get("organizations").get(0).get("id").asText();

        // 3. Submit vulnerable Java snippet for real analysis
        String vulnJava = """
                package com.demo;
                import org.springframework.beans.factory.annotation.Autowired;
                import org.springframework.web.bind.annotation.*;
                import java.sql.Statement;
                import java.security.MessageDigest;

                @RestController
                public class UserController {
                    @Autowired
                    private UserRepository userRepository;

                    private static final String API_KEY = "sk-1234567890abcdefghijklmnop";

                    @GetMapping("/users")
                    public String findUser(String name) throws Exception {
                        System.out.println("searching " + name);
                        String sql = "SELECT * FROM users WHERE name = '" + name + "'";
                        MessageDigest md = MessageDigest.getInstance("MD5");
                        try {
                            return sql;
                        } catch (Exception e) {
                        }
                        return null;
                    }
                }
                """;
        String reviewBody = objectMapper.writeValueAsString(Map.of(
                "organizationId", orgIdA,
                "repositoryName", "demo-vuln-service",
                "title", "Security Review",
                "files", List.of(Map.of("path", "src/main/java/com/demo/UserController.java", "content", vulnJava))
        ));

        MvcResult reviewRes = mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.qualityGateDecision").value("BLOCK"))
                .andExpect(jsonPath("$.aiStatus").isNotEmpty())
                .andReturn();

        JsonNode reviewJson = objectMapper.readTree(reviewRes.getResponse().getContentAsString());
        String reviewId = reviewJson.get("id").asText();
        assertThat(reviewJson.get("criticalCount").asInt() + reviewJson.get("highCount").asInt()).isGreaterThan(0);

        // 4. Verify findings exist and raw secret is redacted
        MvcResult findingsRes = mockMvc.perform(get("/api/v1/reviews/" + reviewId + "/findings")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        String findingsText = findingsRes.getResponse().getContentAsString();
        assertThat(findingsText).doesNotContain("sk-1234567890abcdefghijklmnop");
        assertThat(findingsText).contains("javaparser-ast").contains("OWASP-WEAK-CRYPTO");

        // 5. Verify JSON and PDF reports export cleanly
        mockMvc.perform(get("/api/v1/reviews/" + reviewId + "/report?format=json")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repositoryName").value("demo-vuln-service"));

        byte[] pdfBytes = mockMvc.perform(get("/api/v1/reviews/" + reviewId + "/report?format=pdf")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, Math.min(4, pdfBytes.length))).isEqualTo("%PDF");

        // 6. Verify Dashboard analytics reflect real stored data
        mockMvc.perform(get("/api/v1/analytics/dashboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connectedRepositories").value(1))
                .andExpect(jsonPath("$.totalReviews").value(1));

        // 7. Verify GitHub status honestly reports CONFIGURATION_REQUIRED
        mockMvc.perform(get("/api/v1/integrations/github/status?organizationId=" + orgIdA)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        // 8. Verify ZIP upload works and detects Python defects
        byte[] validZip = createZip(Map.of(
                "app.py", "import subprocess\ndef run(cmd):\n    return eval(cmd)\n"
        ));
        MockMultipartFile zipFile = new MockMultipartFile("file", "py-sample.zip", "application/zip", validZip);
        mockMvc.perform(multipart("/api/v1/uploads/repository")
                        .file(zipFile)
                        .param("organizationId", orgIdA)
                        .param("repositoryName", "py-sample")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filesAnalyzed").value(1));

        // 9. Verify ZipSlip path traversal attack is rejected
        byte[] maliciousZip = createZip(Map.of(
                "../../etc/evil.txt", "pwned"
        ));
        MockMultipartFile badZip = new MockMultipartFile("file", "evil.zip", "application/zip", maliciousZip);
        mockMvc.perform(multipart("/api/v1/uploads/repository")
                        .file(badZip)
                        .param("organizationId", orgIdA)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest());

        // 10. Tenant Isolation: Register User B and ensure User B cannot access User A's review or org
        String registerB = objectMapper.writeValueAsString(Map.of(
                "email", "bob@codeguard.test",
                "password", "StrongPass456!",
                "fullName", "Bob Reviewer",
                "organizationName", "Bob Security"
        ));
        MvcResult regResB = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerB))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenB = objectMapper.readTree(regResB.getResponse().getContentAsString()).get("accessToken").asText();

        mockMvc.perform(get("/api/v1/reviews/" + reviewId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/organizations/" + orgIdA)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    private byte[] createZip(Map<String, String> entries) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (var e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue().getBytes());
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }
}
