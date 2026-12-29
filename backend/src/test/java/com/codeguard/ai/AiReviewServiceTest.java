package com.codeguard.ai;

import com.codeguard.ai.AiReviewService.AiReviewResult;
import com.codeguard.analysis.AnalysisModels.NormalizedFinding;
import com.codeguard.analysis.AnalysisModels.SourceFile;
import com.codeguard.common.CodeGuardProperties;
import com.codeguard.common.Enums.VerificationStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiReviewServiceTest {

    @Mock
    private OllamaAiProvider fakeOllamaProvider;

    @Mock
    private OpenAiCompatibleProvider fakeOpenAiProvider;

    private CodeGuardProperties properties;
    private AiReviewService service;
    private SourceFile sampleFile;

    @BeforeEach
    void setUp() {
        properties = new CodeGuardProperties();
        service = new AiReviewService(
                properties,
                new ObjectMapper(),
                new NoOpAiProvider(),
                fakeOllamaProvider,
                fakeOpenAiProvider
        );
        sampleFile = new SourceFile(
                "src/App.java",
                "public class App {\n    String run(String x) {\n        return x.trim();\n    }\n}\n",
                "Java",
                5
        );
    }

    @Test
    void noOpAiProviderReturnsDegradedStatusWithZeroFindings() {
        properties.getAi().setProvider("none");

        AiReviewResult result = service.review(List.of(sampleFile), "bug");

        assertThat(result.providerUsed()).isEqualTo("none");
        assertThat(result.status()).isEqualTo("DEGRADED_NO_AI");
        assertThat(result.findings()).isEmpty();
        assertThat(result.details()).contains("deterministic");
    }

    @Test
    void rejectsFabricatedFilePathAndOutOfBoundsLineNumbers() throws Exception {
        String aiResponse = """
                {
                  "findings": [
                    {
                      "title": "Ghost file issue",
                      "filePath": "src/DoesNotExist.java",
                      "description": "Fabricated path should be rejected",
                      "category": "BUG",
                      "severity": "HIGH",
                      "startLine": 1,
                      "endLine": 1,
                      "confidence": 0.9
                    },
                    {
                      "title": "Line number beyond EOF",
                      "filePath": "src/App.java",
                      "description": "Out of bounds line should be rejected",
                      "category": "BUG",
                      "severity": "HIGH",
                      "startLine": 99,
                      "endLine": 100,
                      "confidence": 0.85
                    },
                    {
                      "title": "Invalid start line zero",
                      "filePath": "src/App.java",
                      "description": "Start line < 1 should be rejected",
                      "category": "BUG",
                      "severity": "MEDIUM",
                      "startLine": 0,
                      "endLine": 2,
                      "confidence": 0.8
                    },
                    {
                      "title": "End line before start line",
                      "filePath": "src/App.java",
                      "description": "Inverted range should be rejected",
                      "category": "BUG",
                      "severity": "LOW",
                      "startLine": 3,
                      "endLine": 1,
                      "confidence": 0.7
                    }
                  ]
                }
                """;

        List<NormalizedFinding> validated = service.parseAndValidate(
                aiResponse,
                Map.of(sampleFile.path(), sampleFile),
                "ollama"
        );

        assertThat(validated).isEmpty();
    }

    @Test
    void acceptsValidFindingAndCapsVerificationStatusFromConfirmed() {
        properties.getAi().setProvider("ollama");
        when(fakeOllamaProvider.providerName()).thenReturn("ollama");
        when(fakeOllamaProvider.isAvailable()).thenReturn(true);
        when(fakeOllamaProvider.reviewCode(anyString(), anyString())).thenReturn("""
                {
                  "findings": [
                    {
                      "title": "Potential null dereference on input parameter",
                      "filePath": "src/App.java",
                      "description": "Calling trim() without a null check may throw NullPointerException.",
                      "category": "BUG",
                      "severity": "MEDIUM",
                      "startLine": 2,
                      "endLine": 4,
                      "evidence": "return x.trim();",
                      "impact": "Runtime crash when null input is supplied",
                      "recommendation": "Validate x != null before calling trim().",
                      "verificationStatus": "CONFIRMED",
                      "confidence": 0.75
                    },
                    {
                      "title": "Consider documenting method contract",
                      "filePath": "src/App.java",
                      "description": "Missing contract documentation for nullable argument.",
                      "category": "MAINTAINABILITY",
                      "severity": "LOW",
                      "startLine": 2,
                      "endLine": 2,
                      "verificationStatus": "PROBABLE",
                      "confidence": 0.6
                    }
                  ]
                }
                """);

        AiReviewResult result = service.review(List.of(sampleFile), "bug");

        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.findings()).hasSize(2);

        NormalizedFinding first = result.findings().get(0);
        assertThat(first.filePath()).isEqualTo("src/App.java");
        assertThat(first.startLine()).isEqualTo(2);
        assertThat(first.endLine()).isEqualTo(4);
        assertThat(first.aiGenerated()).isTrue();
        // AI alone must never claim CONFIRMED
        assertThat(first.verificationStatus()).isEqualTo(VerificationStatus.REQUIRES_VERIFICATION);

        NormalizedFinding second = result.findings().get(1);
        assertThat(second.verificationStatus()).isEqualTo(VerificationStatus.PROBABLE);
    }
}
