# Security Architecture

## Authentication & Authorization

- **Password Storage:** BCrypt hashing in `users.password_hash`.
- **Stateless JWT:** Signed via JJWT 0.12.6 using `JWT_SECRET` (minimum 64 characters in production).
- **Refresh Token Rotation:** Stored hashed (`SHA-256`) in `refresh_tokens` with revocation support.
- **Login Rate Limiting:** `LoginRateLimiter` enforces `codeguard.security.login-rate-limit-per-minute` (default: `20`).
- **Multi-Tenant RBAC:** Access is scoped by `organization_id` via `organization_members`.

## Secret Management & Redaction

- No real secrets are committed to source control; `.env.example` documents all required variables.
- `SecretRedactor` scrubs API keys, tokens, and credential patterns before storing code evidence or sending context to optional AI providers.
- `server.error.include-message` and `include-stacktrace` are set to `never` to prevent information disclosure.

## Upload & Analysis Safety

- Upload size is enforced at both Nginx (`client_max_body_size 50M`) and Spring Boot (`MAX_UPLOAD_SIZE_MB=50`).
- Archive extraction targets an isolated temporary directory (`ANALYSIS_TEMP_DIR=/tmp/codeguard-analysis`) with file count (`ANALYSIS_MAX_FILES=500`), per-file size (`ANALYSIS_MAX_FILE_SIZE_KB=512`), and execution timeout (`ANALYSIS_TIMEOUT_SECONDS=120`) limits.
- Backend Docker image executes as non-root user `codeguard` on `eclipse-temurin:21-jre-alpine`.

## AI Data Privacy

- `AI_PROVIDER=none` is the default—zero code leaves the environment.
- `AI_LOCAL_ONLY=true` prevents accidental calls to external cloud LLM APIs unless explicitly disabled.
- AI prompts live in versioned classpath templates under `backend/src/main/resources/prompts/`.

## Edge & Proxy Hardening

`infrastructure/nginx/nginx.conf` configures:
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: DENY`
- `Referrer-Policy: strict-origin-when-cross-origin`
- `Permissions-Policy` & `Content-Security-Policy`
- Explicit `403` deny rule on `/actuator/prometheus`
