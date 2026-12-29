# System Architecture

CodeGuard AI follows a modular monolith backend architecture built on Spring Boot 3.5 (Java 21) paired with a React + Vite SPA frontend.

```mermaid
flowchart TD
    subgraph Client["Client Layer"]
        Browser["React + Vite SPA"]
    end

    subgraph Edge["Edge / Proxy (Optional)"]
        Nginx["Nginx Reverse Proxy\n(Security Headers, 50M Upload)"]
    end

    subgraph Backend["Spring Boot 3.5 Backend (Java 21)"]
        Security["Auth & Security Filter Chain\n(JWT, Rate Limit, CorrelationId)"]
        API["REST Controllers (/api/v1/*)\nOpenAPI / Swagger UI"]
        Services["Domain Services\n(Org, Repo, Review, Policy, Audit, Notification)"]
        Async["Async Review Executor\n(review_jobs worker pool)"]
        Static["Static Analysis Engine\n(JavaParser AST + Rule Scanners)"]
        AI["AI Engine Abstraction\n(None | Ollama | OpenAI-compatible)"]
        Gate["Quality Gate Evaluator"]
        Redactor["SecretRedactor"]
        Report["PDF Report Exporter (PDFBox)"]
    end

    subgraph Data["Data & Optional Services"]
        PG[("PostgreSQL 16 + pgvector\n(or H2 in dev)")]
        FS[("Temp Analysis Workspace\n(/tmp/codeguard-analysis)")]
        Redis[("Redis (Optional)")]
        Ollama[("Ollama Local LLM (Optional)")]
        GH["GitHub API / Webhooks (Optional)"]
    end

    subgraph Obs["Observability (Optional)"]
        Prom["Prometheus"]
        Graf["Grafana"]
    end

    Browser --> Nginx
    Nginx --> Security
    Browser -. "dev direct" .-> Security
    Security --> API
    API --> Services
    Services --> PG
    Services --> Async
    Async --> FS
    Async --> Static
    Async --> Redactor
    Redactor --> AI
    AI -. "if enabled" .-> Ollama
    Static --> Gate
    AI --> Gate
    Gate --> PG
    Services --> Report
    Services -. "optional" .-> Redis
    API -. "optional" .-> GH
    Prom -. "scrapes /actuator/prometheus" .-> Backend
    Graf -.-> Prom
```

## Module Boundaries

- **`auth`**: JWT generation/validation, refresh token rotation, Spring Security config, login rate limiter.
- **`common`**: API envelopes (`ApiResponse`), global exception handling, `CorrelationIdFilter`, `SecretRedactor`, `HashUtils`, `CodeGuardProperties`, `AsyncConfig`, `OpenApiConfig`.
- **`user` & `organization`**: Multi-tenant users, organizations, and role memberships.
- **`audit` & `notification`**: Compliance trail logging and in-app user notifications.
- **Analysis & Review Pipeline**: Safe archive extraction, file snapshot persistence, repository chunking, deterministic AST/rule analysis, optional AI enrichment, quality gate evaluation.
- **Observability**: Spring Boot Actuator exposes `/actuator/health`, `/actuator/info`, `/actuator/metrics`, and `/actuator/prometheus`.
