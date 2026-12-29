# Database Design

The schema is managed by Flyway (`backend/src/main/resources/db/migration/V1__initial_schema.sql`) and is compatible with both **PostgreSQL 16+ (with pgvector)** and **H2 (PostgreSQL compatibility mode)**.

## Entity-Relationship Diagram

```mermaid
erDiagram
    users ||--o{ refresh_tokens : has
    users ||--o{ organization_members : joins
    users ||--o{ organizations : creates
    users ||--o{ repositories : creates
    users ||--o{ reviews : triggers
    users ||--o{ review_feedback : writes
    users ||--o{ notifications : receives

    organizations ||--o{ organization_members : contains
    organizations ||--o{ github_installations : configures
    organizations ||--o{ repositories : owns
    organizations ||--o{ quality_policies : defines
    organizations ||--o{ reviews : scopes
    organizations ||--o{ findings : scopes
    organizations ||--o{ repository_chunks : scopes
    organizations ||--o{ technical_debt_records : tracks
    organizations ||--|| workspace_settings : configures

    repositories ||--o{ pull_requests : tracks
    repositories ||--o{ reviews : analyzed_by
    repositories ||--o{ findings : contains
    repositories ||--o{ repository_chunks : indexed_as
    repositories ||--o{ dependency_records : maps
    repositories ||--o{ technical_debt_records : measures

    pull_requests ||--o{ changed_files : includes
    pull_requests ||--o{ reviews : reviewed_in

    reviews ||--o{ review_jobs : executes_via
    reviews ||--o{ findings : produces
    reviews ||--o{ analysis_tool_results : records
    reviews ||--o{ dependency_records : detects
    reviews ||--o{ production_risk_scenarios : identifies
    reviews ||--o{ test_gap_records : highlights
    reviews ||--o{ review_feedback : receives
    reviews ||--o{ review_file_snapshots : snapshots

    findings ||--o{ review_feedback : annotated_by

    users {
        uuid id PK
        varchar email UK
        varchar full_name
        varchar system_role
        boolean active
    }
    organizations {
        uuid id PK
        varchar name
        varchar slug UK
        varchar plan_tier
    }
    repositories {
        uuid id PK
        uuid organization_id FK
        varchar full_name
        varchar provider
        varchar primary_language
    }
    reviews {
        uuid id PK
        uuid organization_id FK
        uuid repository_id FK
        varchar status
        int quality_score
        varchar quality_gate_decision
    }
    findings {
        uuid id PK
        uuid review_id FK
        varchar rule_id
        varchar fingerprint
        varchar severity
        varchar category
        varchar verification_status
    }
    repository_chunks {
        uuid id PK
        uuid repository_id FK
        varchar file_path
        varchar content_hash
        text embedding_json
    }
    quality_policies {
        uuid id PK
        uuid organization_id FK
        int version
        int max_critical_findings
        boolean block_on_secrets
        boolean allow_ai_only_blocking
    }
```

## Table Groups

1. **Identity & Multi-tenancy:** `users`, `refresh_tokens`, `organizations`, `organization_members`, `workspace_settings`.
2. **Source & Integrations:** `github_installations`, `repositories`, `pull_requests`, `changed_files`, `webhook_events`.
3. **Review Pipeline & Results:** `reviews`, `review_jobs`, `review_file_snapshots`, `analysis_tool_results`, `findings`, `review_feedback`.
4. **Engineering Intelligence:** `repository_chunks`, `dependency_records`, `production_risk_scenarios`, `test_gap_records`, `technical_debt_records`.
5. **Governance & Operations:** `quality_policies`, `audit_logs`, `notifications`.

## Indexing Strategy

Key indexes defined in `V1__initial_schema.sql`:
- `idx_org_members_user` on `organization_members(user_id)`
- `idx_repos_org` on `repositories(organization_id)`
- `idx_reviews_org` and `idx_reviews_repo` sorted by `created_at DESC`
- `idx_findings_review`, `idx_findings_org_sev`, `idx_findings_repo_fp`
- `idx_chunks_repo`, `idx_deps_repo`, `idx_snapshots_review`
- `idx_audit_org` (`organization_id, created_at DESC`), `idx_notif_user` (`user_id, read_flag`)

## pgvector Note

The initial schema stores embeddings as `embedding_json` (`TEXT`) for H2/PostgreSQL portability. The Docker PostgreSQL container enables `CREATE EXTENSION IF NOT EXISTS vector;` via `infrastructure/docker/postgres-pgvector-init.sql` so future migrations can add a native `vector(768)` / `vector(1536)` column with an HNSW index.
