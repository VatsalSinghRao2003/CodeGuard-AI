# Review Pipeline

Every code review executes asynchronously via a persisted `review_jobs` record with idempotency protection and bounded retries.

```mermaid
sequenceDiagram
    actor User
    participant API as Backend API
    participant DB as PostgreSQL / H2
    participant Worker as Async Review Worker
    participant Static as Static Analysis Engine
    participant AI as AI Engine (Optional)
    participant Gate as Quality Gate Evaluator

    User->>API: Upload ZIP or Trigger PR Review
    API->>DB: Create reviews + review_jobs (QUEUED)
    API-->>User: 202 Accepted (reviewId)

    Worker->>DB: Claim job (idempotency_key, locked_at)
    Worker->>Worker: Safe extract to /tmp/codeguard-analysis
    Worker->>DB: Update progress (PARSING / INDEXING)
    Worker->>DB: Save review_file_snapshots & repository_chunks

    Worker->>Static: Run JavaParser AST + rule scanners
    Static-->>Worker: Deterministic findings + tool_results
    Worker->>Worker: SecretRedactor scrubs snippets

    opt AI_PROVIDER != none
        Worker->>AI: Analyze redacted context (bounded tokens)
        AI-->>Worker: AI-assisted findings (ai_generated=true)
    end

    Worker->>DB: Persist findings, dependencies, risk scenarios, test gaps
    Worker->>Gate: Evaluate active quality_policies
    Gate-->>Worker: Decision (PASS | WARN | REQUIRE_HUMAN_APPROVAL | BLOCK)

    Worker->>DB: Finalize reviews (COMPLETED, score, counts, duration_ms)
    Worker->>DB: Create notification & audit_log entry
    Worker->>Worker: Cleanup temp workspace
```

## Stages & Resilience

- **Progress Tracking:** `reviews.progress_percent` and `reviews.current_stage` update as the pipeline advances.
- **Retry Handling:** `review_jobs.attempt_count` tracks retries up to `max_attempts` (default `2`), storing errors in `last_error`.
- **Execution Bounds:** Worker pool size defaults to `4` threads (`codeguard.analysis.worker-threads`), with a `120s` analysis timeout.
- **Deterministic Guarantee:** If optional AI fails, static findings are preserved and `reviews.ai_status` records the fallback state.
