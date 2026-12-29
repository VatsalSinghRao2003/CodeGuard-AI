package com.codeguard.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "codeguard")
public class CodeGuardProperties {
    private Cors cors = new Cors();
    private Security security = new Security();
    private Ai ai = new Ai();
    private Github github = new Github();
    private Analysis analysis = new Analysis();
    private Redis redis = new Redis();

    public Cors getCors() { return cors; }
    public void setCors(Cors cors) { this.cors = cors; }
    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }
    public Ai getAi() { return ai; }
    public void setAi(Ai ai) { this.ai = ai; }
    public Github getGithub() { return github; }
    public void setGithub(Github github) { this.github = github; }
    public Analysis getAnalysis() { return analysis; }
    public void setAnalysis(Analysis analysis) { this.analysis = analysis; }
    public Redis getRedis() { return redis; }
    public void setRedis(Redis redis) { this.redis = redis; }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173");
        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
    }

    public static class Security {
        private String jwtSecret;
        private long accessExpirationMs = 900_000L;
        private long refreshExpirationMs = 604_800_000L;
        private int loginRateLimitPerMinute = 20;
        private List<String> trustedProxies = List.of();

        public String getJwtSecret() { return jwtSecret; }
        public void setJwtSecret(String jwtSecret) { this.jwtSecret = jwtSecret; }
        public long getAccessExpirationMs() { return accessExpirationMs; }
        public void setAccessExpirationMs(long accessExpirationMs) { this.accessExpirationMs = accessExpirationMs; }
        public long getRefreshExpirationMs() { return refreshExpirationMs; }
        public void setRefreshExpirationMs(long refreshExpirationMs) { this.refreshExpirationMs = refreshExpirationMs; }
        public int getLoginRateLimitPerMinute() { return loginRateLimitPerMinute; }
        public void setLoginRateLimitPerMinute(int loginRateLimitPerMinute) { this.loginRateLimitPerMinute = loginRateLimitPerMinute; }
        public List<String> getTrustedProxies() { return trustedProxies; }
        public void setTrustedProxies(List<String> trustedProxies) { this.trustedProxies = trustedProxies; }
    }

    public static class Ai {
        private String provider = "none";
        private boolean localOnly = true;
        private int timeoutSeconds = 45;
        private int maxRetries = 2;
        private int maxContextTokens = 6000;
        private Ollama ollama = new Ollama();
        private OpenAi openai = new OpenAi();

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public boolean isLocalOnly() { return localOnly; }
        public void setLocalOnly(boolean localOnly) { this.localOnly = localOnly; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
        public int getMaxRetries() { return maxRetries; }
        public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
        public int getMaxContextTokens() { return maxContextTokens; }
        public void setMaxContextTokens(int maxContextTokens) { this.maxContextTokens = maxContextTokens; }
        public Ollama getOllama() { return ollama; }
        public void setOllama(Ollama ollama) { this.ollama = ollama; }
        public OpenAi getOpenai() { return openai; }
        public void setOpenai(OpenAi openai) { this.openai = openai; }

        public static class Ollama {
            private String baseUrl = "http://localhost:11434";
            private String model = "qwen2.5-coder:7b";
            private String embeddingModel = "nomic-embed-text";

            public String getBaseUrl() { return baseUrl; }
            public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
            public String getModel() { return model; }
            public void setModel(String model) { this.model = model; }
            public String getEmbeddingModel() { return embeddingModel; }
            public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
        }

        public static class OpenAi {
            private String baseUrl = "https://api.openai.com/v1";
            private String apiKey = "";
            private String model = "gpt-4o-mini";
            private String embeddingModel = "text-embedding-3-small";

            public String getBaseUrl() { return baseUrl; }
            public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
            public String getApiKey() { return apiKey; }
            public void setApiKey(String apiKey) { this.apiKey = apiKey; }
            public String getModel() { return model; }
            public void setModel(String model) { this.model = model; }
            public String getEmbeddingModel() { return embeddingModel; }
            public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
        }
    }

    public static class Github {
        private String clientId = "";
        private String clientSecret = "";
        private String appId = "";
        private String webhookSecret = "";
        private String apiBaseUrl = "https://api.github.com";
        private String callbackUrl = "http://localhost:5173/integrations/github/callback";

        public String getClientId() { return clientId; }
        public void setClientId(String clientId) { this.clientId = clientId; }
        public String getClientSecret() { return clientSecret; }
        public void setClientSecret(String clientSecret) { this.clientSecret = clientSecret; }
        public String getAppId() { return appId; }
        public void setAppId(String appId) { this.appId = appId; }
        public String getWebhookSecret() { return webhookSecret; }
        public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
        public String getApiBaseUrl() { return apiBaseUrl; }
        public void setApiBaseUrl(String apiBaseUrl) { this.apiBaseUrl = apiBaseUrl; }
        public String getCallbackUrl() { return callbackUrl; }
        public void setCallbackUrl(String callbackUrl) { this.callbackUrl = callbackUrl; }

        public boolean isConfigured() {
            return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
        }
    }

    public static class Analysis {
        private String tempDir = "/tmp/codeguard-analysis";
        private int maxUploadSizeMb = 50;
        private int timeoutSeconds = 120;
        private int maxFiles = 500;
        private int maxFileSizeKb = 512;
        private int workerThreads = 4;

        public String getTempDir() { return tempDir; }
        public void setTempDir(String tempDir) { this.tempDir = tempDir; }
        public int getMaxUploadSizeMb() { return maxUploadSizeMb; }
        public void setMaxUploadSizeMb(int maxUploadSizeMb) { this.maxUploadSizeMb = maxUploadSizeMb; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
        public int getMaxFiles() { return maxFiles; }
        public void setMaxFiles(int maxFiles) { this.maxFiles = maxFiles; }
        public int getMaxFileSizeKb() { return maxFileSizeKb; }
        public void setMaxFileSizeKb(int maxFileSizeKb) { this.maxFileSizeKb = maxFileSizeKb; }
        public int getWorkerThreads() { return workerThreads; }
        public void setWorkerThreads(int workerThreads) { this.workerThreads = workerThreads; }
    }

    public static class Redis {
        private boolean enabled = false;
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }
}
