# CodeGuard AI

**Enterprise-Grade AI-Powered Code Review & Software Engineering Intelligence Platform**

CodeGuard AI combines deterministic static analysis (JavaParser AST, pattern/rule engines, secret detection, architectural layering checks) with optional, privacy-first LLM reasoning (local Ollama or OpenAI-compatible APIs) to produce verifiable, actionable code review findings and enforce configurable quality gates.

> **Honest Mode Philosophy:** CodeGuard AI runs completely out of the box with `AI_PROVIDER=none` in deterministic static-analysis-only mode. External integrations (GitHub Apps/Webhooks, Ollama, OpenAI-compatible LLMs, Redis, Prometheus/Grafana) are strictly optional and clearly labeled as unconfigured rather than mocked.

---

## Architecture Overview

```mermaid
flowchart LR
    User["Developer / Security Lead"] --> Web["React + Vite Frontend"]
    Web --> Proxy["Nginx Reverse Proxy (optional)"]
    Proxy --> API["Spring Boot 3.5 Backend (Java 21)"]
    Web -. "direct in dev" .-> API

    API --> Auth["JWT Auth & RBAC"]
    API --> Pipeline["Async Review Pipeline"]
    Pipeline --> Static["Static Analysis Engine (JavaParser AST + Rules)"]
    Pipeline --> AI["AI Reasoning Engine (Optional: Ollama / OpenAI)"]
    Pipeline --> Gate["Deterministic Quality Gate"]

    API --> DB[("PostgreSQL 16 + pgvector (or H2 dev)")]
    Pipeline --> DB
    API -. "optional" .-> Redis[("Redis Cache")]
    API -. "optional" .-> GitHub["GitHub Webhooks / API"]
    Prom["Prometheus (optional)"] -. "scrapes /actuator/prometheus" .-> API
    Graf["Grafana (optional)"] -.-> Prom
```

---

## Feature Matrix

| Capability | Status | Notes |
| --- | --- | --- |
| JWT Authentication & Refresh Tokens | Built-in | BCrypt hashing, rotating refresh tokens, login rate limiting |
| Multi-tenant Organizations & RBAC | Built-in | `ADMIN`, `SECURITY_LEAD`, `DEVELOPER`, `VIEWER` roles |
| ZIP Repository Upload & Safe Extraction | Built-in | Size/file limits, path traversal protection, temp workspace cleanup |
| Deterministic Static Analysis | Built-in | JavaParser AST analysis, multi-language rule checks, secret redaction |
| Backdoor, Loophole & Optimization Analyzers | Built-in | `BackdoorAndMalwareAnalyzer`, `SecurityLoopholeAnalyzer`, and `OptimizationAnalyzer` integrated into the pipeline |
| Async Review Jobs | Built-in | Non-blocking background review execution with live status polling |
| Optional AI Review Engine | Optional | Supports `none` (default), local `ollama`, or `openai`-compatible API |
| Quality Gate Policies | Built-in | Configurable thresholds; AI-only findings never block unless explicitly allowed |
| PDF & SARIF Export | Built-in | Apache PDFBox report generation and SARIF output for CI/CD code scanning |
| Local CLI Scanner | Built-in | Run reviews from the terminal via `scripts/codeguard-cli.py` |
| Snapshot Deletion (Privacy) | Built-in | Endpoint to purge stored review file snapshots while preserving findings and audit logs |
| Audit Logging & Correlation IDs | Built-in | Structured MDC logging with `correlationId` |
| OpenAPI / Swagger UI | Built-in | Available at `/swagger-ui.html` |
| Observability (Actuator / Prometheus) | Built-in | `/actuator/health` and `/actuator/prometheus`; optional Grafana dashboard |
| GitHub Integration | Optional | Requires GitHub App credentials and webhook secret |
| Redis | Optional | Disabled by default (`REDIS_ENABLED=false`) |
| pgvector Native Vector Search | Optional | `pgvector/pgvector:pg16` enabled in Docker; schema uses portable `TEXT` JSON embeddings by default |

---

## Quickstart: Local Development (No Docker)

### Prerequisites
- **Java 21** (Eclipse Temurin recommended)
- **Maven 3.9+**
- **Node.js 20+** and **npm**

### 1. Configure Environment
```bash
cp .env.example .env
# Edit .env if needed. Defaults run in dev mode with H2 and AI_PROVIDER=none.
```

### 2. Start the Backend
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
- Uses embedded H2 in PostgreSQL compatibility mode (`./data/codeguard-dev`).
- Flyway automatically runs `V1__initial_schema.sql`.
- API runs at `http://localhost:8080`
- Swagger UI at `http://localhost:8080/swagger-ui.html`
- Health check at `http://localhost:8080/actuator/health`

### 3. Start the Frontend
```bash
cd frontend
npm ci
npm run dev
```
- Frontend runs at `http://localhost:5173` and connects to `VITE_API_BASE_URL` (default `http://localhost:8080/api/v1`).

---

## Quickstart: Docker Compose

### 1. Prepare `.env`
```bash
cp .env.example .env
```
Set required values in `.env`:
- `DB_PASSWORD` (strong password for PostgreSQL)
- `JWT_SECRET` (64+ character random secret)
- `GRAFANA_ADMIN_PASSWORD` (only required when using the `monitoring` profile)

### 2. Start Core Stack (PostgreSQL + pgvector, Backend, Frontend)
```bash
docker compose up -d --build
```
- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8080`
- PostgreSQL + pgvector: `localhost:5432`

### 3. Optional Profiles
Combine any optional profiles as needed:
```bash
# Local AI with Ollama
docker compose --profile ai up -d

# Redis cache
docker compose --profile redis up -d

# Nginx reverse proxy (port 80)
docker compose --profile proxy up -d

# Prometheus (9090) & Grafana (3001)
docker compose --profile monitoring up -d

# Everything together
docker compose --profile ai --profile redis --profile proxy --profile monitoring up -d
```

When using the `ai` profile, pull the configured models into the Ollama container:
```bash
docker compose exec ollama ollama pull qwen2.5-coder:7b
docker compose exec ollama ollama pull nomic-embed-text
```

### Cloud Deployment (Render + Vercel)
- **Backend & PostgreSQL:** Blueprint provided in [`render.yaml`](render.yaml) (Docker runtime, health check on `/actuator/health`, auto-generated `JWT_SECRET`).
- **Frontend:** SPA rewrites and security headers configured in [`frontend/vercel.json`](frontend/vercel.json). Set `VITE_API_BASE_URL` to your deployed backend URL and configure `CORS_ALLOWED_ORIGINS` on the backend.

### Local CLI
Run automated repository scans from the command line or CI pipelines using `scripts/codeguard-cli.py` (see script `--help` for flags and SARIF output options).

---

## Security Philosophy

- **Deterministic First:** Static analysis produces reproducible, evidence-backed findings.
- **No Unverified Blocking:** `allow_ai_only_blocking` defaults to `false` in `quality_policies`.
- **Secret Redaction:** `SecretRedactor` scrubs credentials before persistence or LLM prompting.
- **Local-Only AI Default:** `AI_LOCAL_ONLY=true` prevents accidental egress of source code to external LLM providers.
- **Safe Extraction & Non-Root Runtime:** Uploaded archives are bounded (`MAX_UPLOAD_SIZE_MB`, `ANALYSIS_MAX_FILES`), and the backend container runs as a non-root `codeguard` user.
- **Zero Hardcoded Secrets:** All credentials are injected through environment variables documented in [`.env.example`](.env.example).

---

## Repository Layout

```text
.
├── backend/            # Spring Boot 3.5 (Java 21) REST API & analysis engine
├── frontend/           # React + Vite web application
├── infrastructure/     # Dockerfiles, Nginx, Prometheus, Grafana, pgvector init
├── benchmark/          # Intentionally flawed fixtures & ground-truth manifest
├── documentation/      # Architecture, SRS, DB design, API, security & ops docs
├── .github/workflows/  # GitHub Actions CI pipeline
├── docker-compose.yml  # Multi-profile container orchestration
└── .env.example        # Environment variable template
```

---

## Documentation

| Document | Description |
| --- | --- |
| [PROJECT_OVERVIEW.md](documentation/PROJECT_OVERVIEW.md) | Vision, goals, scope, and personas |
| [SOFTWARE_REQUIREMENTS_SPECIFICATION.md](documentation/SOFTWARE_REQUIREMENTS_SPECIFICATION.md) | Functional & non-functional requirements |
| [SYSTEM_ARCHITECTURE.md](documentation/SYSTEM_ARCHITECTURE.md) | Component diagram & architectural boundaries |
| [DATABASE_DESIGN.md](documentation/DATABASE_DESIGN.md) | ER diagram & normalized schema reference |
| [API_DOCUMENTATION.md](documentation/API_DOCUMENTATION.md) | REST API conventions, auth & endpoints |
| [SECURITY_ARCHITECTURE.md](documentation/SECURITY_ARCHITECTURE.md) | Auth, RBAC, secrets, upload & AI safety |
| [AI_ENGINE_DESIGN.md](documentation/AI_ENGINE_DESIGN.md) | Provider abstraction, prompts & guardrails |
| [REPOSITORY_INDEXING_DESIGN.md](documentation/REPOSITORY_INDEXING_DESIGN.md) | Chunking, hashing & optional embeddings |
| [REVIEW_PIPELINE.md](documentation/REVIEW_PIPELINE.md) | End-to-end review sequence & job lifecycle |
| [QUALITY_GATE_DESIGN.md](documentation/QUALITY_GATE_DESIGN.md) | Policy evaluation & blocking semantics |
| [TESTING_STRATEGY.md](documentation/TESTING_STRATEGY.md) | Unit, integration, benchmark & CI testing |
| [DEPLOYMENT_GUIDE.md](documentation/DEPLOYMENT_GUIDE.md) | Docker, proxy, observability & hardening |
| [BACKUP_AND_RECOVERY.md](documentation/BACKUP_AND_RECOVERY.md) | PostgreSQL backups, restore, retention, snapshot deletion & rollback |
| [PRODUCTION_RELEASE_CHECKLIST.md](documentation/PRODUCTION_RELEASE_CHECKLIST.md) | Pre-flight security, migration, monitoring & rollback checklist |
| [DEVELOPMENT_SETUP.md](documentation/DEVELOPMENT_SETUP.md) | Local tooling & workflow |
| [CONTRIBUTING.md](documentation/CONTRIBUTING.md) | Coding standards & PR guidelines |
| [TROUBLESHOOTING.md](documentation/TROUBLESHOOTING.md) | Common issues & diagnostics |
| [ARCHITECTURE_DECISIONS.md](documentation/ARCHITECTURE_DECISIONS.md) | Key Architecture Decision Records (ADRs) |
