package com.codeguard.ai;

public interface AiProviderClient {
    String providerName();
    boolean isAvailable();
    String reviewCode(String systemPrompt, String userPrompt);
}
