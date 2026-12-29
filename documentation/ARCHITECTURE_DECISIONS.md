# Architecture Decision Records (ADRs)

## ADR-001: Modular Monolith on Spring Boot 3.5 (Java 21)
- **Status:** Accepted
- **Context:** The platform needs strong typing, mature security/JPA ecosystems, fast AST analysis (JavaParser), and straightforward local/Docker operation without microservice overhead.
- **Decision:** Build the backend as a single modular Spring Boot 3.5 application with clear package boundaries (`auth`, `common`, `organization`, `user`, `audit`, `notification`, and analysis pipeline modules).

## ADR-002: Deterministic Static Analysis First, Optional AI Second
- **Status:** Accepted
- **Context:** Teams require reproducible, trustworthy findings and often cannot send proprietary source code to third-party LLM APIs.
- **Decision:** Default to `AI_PROVIDER=none` and `AI_LOCAL_ONLY=true`. Support local Ollama and OpenAI-compatible APIs as optional enrichments, and set `allow_ai_only_blocking=false` by default in `quality_policies`.

## ADR-003: Dual Database Portability (H2 Dev / PostgreSQL 16 + pgvector Prod)
- **Status:** Accepted
- **Context:** Contributors should be able to start the backend locally without Docker, while production deployments require PostgreSQL 16 and future native vector search.
- **Decision:** Keep Flyway `V1__initial_schema.sql` compatible with H2 PostgreSQL mode and PostgreSQL 16, storing embeddings in `repository_chunks.embedding_json` (`TEXT`). Enable `pgvector` in Docker via `infrastructure/docker/postgres-pgvector-init.sql` for future native vector migrations.

## ADR-004: Honest Integration States Over Mocked Data
- **Status:** Accepted
- **Context:** Simulated GitHub or AI responses mislead users during security reviews.
- **Decision:** Unconfigured integrations explicitly report `CONFIGURATION_REQUIRED` or disabled states instead of returning fabricated results.

## ADR-005: Profile-Based Docker Compose Orchestration
- **Status:** Accepted
- **Context:** Not every deployment needs Ollama, Redis, Nginx, Prometheus, and Grafana.
- **Decision:** Keep `postgres`, `backend`, and `frontend` in the default profile, and isolate `redis`, `ai`, `proxy`, and `monitoring` behind optional Compose profiles.
