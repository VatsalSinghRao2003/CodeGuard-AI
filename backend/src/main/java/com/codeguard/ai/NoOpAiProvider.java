package com.codeguard.ai;

import org.springframework.stereotype.Component;

/**
 * Degraded no-op AI provider used when AI_PROVIDER=none or no provider is configured.
 */
@Component
public class NoOpAiProvider implements AiProviderClient {

    @Override
    public String providerName() {
        return "none";
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public String reviewCode(String systemPrompt, String userPrompt) {
        return "{\"findings\":[]}";
    }
}
