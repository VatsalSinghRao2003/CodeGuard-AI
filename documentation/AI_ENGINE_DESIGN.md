# AI Engine Design

CodeGuard AI treats AI as an **optional reasoning layer** on top of deterministic static analysis—never as a replacement for verifiable static checks.

## Provider Modes

Controlled via environment variables (`codeguard.ai.*` in `application.yml`):

| Mode (`AI_PROVIDER`) | Behavior | Default |
| --- | --- | --- |
| `none` | Deterministic static analysis only; zero network calls. | Yes |
| `ollama` | Local inference via `OLLAMA_BASE_URL` (`qwen2.5-coder:7b` / `nomic-embed-text`). | No |
| `openai` | OpenAI-compatible API; requires `AI_LOCAL_ONLY=false` and `OPENAI_API_KEY`. | No |

## Prompt Templates

Versioned prompts are stored in `backend/src/main/resources/prompts/`:
- `review-security-v1.txt` — Security reasoning and remediation verification.
- `review-bug-v1.txt` — Correctness, nullability, and concurrency analysis.
- `review-architecture-v1.txt` — Layering, coupling, and maintainability review.

## Guardrails

1. **Redaction First:** Code snippets pass through `SecretRedactor` before prompt construction.
2. **Token Bounding:** Context is capped at `AI_MAX_CONTEXT_TOKENS` (default `6000`).
3. **Timeouts & Retries:** Bounded by `AI_TIMEOUT_SECONDS` (`45s`) and `AI_MAX_RETRIES` (`2`).
4. **Provenance Tracking:** Every finding records `ai_generated`, `tool_source`, `verification_status`, and `confidence`.
5. **Graceful Degradation:** If an AI provider is unreachable or times out, the review completes with static findings and records the condition in `reviews.ai_status`.
6. **Blocking Safety:** By default, `quality_policies.allow_ai_only_blocking` is `false`.
