# Software Requirements Specification (SRS)

## 1. Functional Requirements

| ID | Requirement | Priority |
| --- | --- | --- |
| FR-01 | Users shall register, authenticate via JWT access/refresh tokens, and manage sessions securely. | Must |
| FR-02 | The system shall support multi-tenant organizations with role-based membership (`ADMIN`, `SECURITY_LEAD`, `DEVELOPER`, `VIEWER`). | Must |
| FR-03 | Users shall upload repositories as bounded ZIP archives (default max 50 MB / 500 files) for analysis. | Must |
| FR-04 | The system shall execute an asynchronous review pipeline combining deterministic static analysis and optional AI reasoning. | Must |
| FR-05 | Findings shall store rule ID, fingerprint, severity, category, file path, line range, evidence, remediation, tool source, and verification status. | Must |
| FR-06 | Organizations shall configure quality gate policies with severity thresholds, secret blocking, and `allow_ai_only_blocking` control. | Must |
| FR-07 | Users shall submit review feedback (accept, dismiss, false positive, comment) linked to reviews or individual findings. | Should |
| FR-08 | The system shall track architectural dependencies, circular imports, production risk scenarios, test gaps, and technical debt trends. | Should |
| FR-09 | The system shall export review reports in PDF format using Apache PDFBox. | Should |
| FR-10 | The system shall record security-relevant actions in `audit_logs` with correlation IDs and client IP addresses. | Must |
| FR-11 | The system shall optionally integrate with GitHub Apps and verified webhooks (`webhook_events`). | Could |

## 2. Non-Functional Requirements

| Category | Target |
| --- | --- |
| **Security** | BCrypt passwords, HMAC-signed JWTs, rotating hashed refresh tokens, login rate limiting, secret redaction before persistence/LLM calls, non-root runtime containers. |
| **Reliability** | Idempotent `review_jobs` with retry limits (`max_attempts = 2`), graceful shutdown, Flyway-managed schema migrations. |
| **Portability** | Same Flyway `V1__initial_schema.sql` runs on H2 (PostgreSQL mode) for dev and PostgreSQL 16 + pgvector for production. |
| **Observability** | Structured MDC logging (`correlationId`), Spring Boot Actuator health/metrics, Prometheus scrape endpoint `/actuator/prometheus`. |
| **Performance** | Asynchronous analysis worker pool (`worker-threads: 4`), Hibernate JDBC batching (`batch_size: 50`), indexed queries for org/repo/review views. |
| **Privacy** | `AI_LOCAL_ONLY=true` by default; `AI_PROVIDER=none` works offline with zero external calls. |
