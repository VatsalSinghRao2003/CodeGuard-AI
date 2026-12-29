# Repository Indexing Design

Repository indexing prepares uploaded or synced source code for deterministic analysis, deduplication, and optional semantic retrieval.

## Chunking Model (`repository_chunks`)

| Column | Purpose |
| --- | --- |
| `organization_id`, `repository_id` | Multi-tenant scoping |
| `file_path`, `start_line`, `end_line` | Exact source location |
| `symbol_name`, `chunk_type` | Logical unit (class, method, function, block) |
| `content_hash` | SHA-256 hash for change detection & caching |
| `language` | Detected source language |
| `embedding_model`, `embedding_json` | Optional vector representation (portable JSON text) |

## Exclusion Defaults

Configured via `workspace_settings.excluded_paths`:
```text
node_modules,dist,target,build,.git,coverage
```

## File Snapshots (`review_file_snapshots`)

Point-in-time copies of analyzed files are persisted per review so findings remain inspectable even after the temporary workspace under `/tmp/codeguard-analysis` is cleaned up.

## Scaling to Native pgvector

For large production repositories running on `pgvector/pgvector:pg16`, the initialization script `infrastructure/docker/postgres-pgvector-init.sql` enables the `vector` extension and documents how to add a native `vector(768)` / `vector(1536)` column and HNSW index in a future Flyway migration.
