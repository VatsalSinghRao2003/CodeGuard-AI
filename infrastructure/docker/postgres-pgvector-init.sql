-- ============================================================
-- CodeGuard AI - PostgreSQL + pgvector Initialization Script
-- ============================================================
-- Executed automatically on first database volume startup by
-- the pgvector/pgvector:pg16 container entrypoint.

CREATE EXTENSION IF NOT EXISTS vector;

-- Optional vector column guidance:
-- The core Flyway migration (V1__initial_schema.sql) stores
-- embeddings in repository_chunks.embedding_json (TEXT) so it
-- remains portable between H2 (dev) and PostgreSQL (prod).
--
-- For large repositories on PostgreSQL + pgvector, a future
-- migration can add a native vector column and HNSW index, e.g.:
--
--   ALTER TABLE repository_chunks
--     ADD COLUMN IF NOT EXISTS embedding_vec vector(768);
--
--   CREATE INDEX IF NOT EXISTS idx_chunks_embedding_hnsw
--     ON repository_chunks
--     USING hnsw (embedding_vec vector_cosine_ops);
--
-- Dimension reference:
--   - nomic-embed-text (Ollama): 768
--   - text-embedding-3-small (OpenAI): 1536
