# Troubleshooting

## Docker Compose Fails Immediately (`DB_PASSWORD must be set`)
Copy `.env.example` to `.env` and populate `DB_PASSWORD` and `JWT_SECRET`. When using `--profile monitoring`, also set `GRAFANA_ADMIN_PASSWORD`.

## Backend Fails to Start in `dev` Profile (Flyway / H2)
- Confirm you are running **Java 21** (`java -version`).
- If `./backend/data/codeguard-dev` was corrupted during an aborted migration, stop the backend and remove `./backend/data/` so Flyway recreates the clean dev database.

## PostgreSQL Connection Refused
- Verify container health: `docker compose ps postgres`
- Check logs: `docker compose logs postgres`
- Ensure `DB_URL` uses hostname `postgres` inside Docker Compose and `localhost` when running the backend on the host.

## ZIP Upload Rejected (413 Payload Too Large)
- Default limit is **50 MB** in both Spring Boot (`MAX_UPLOAD_SIZE_MB`) and Nginx (`client_max_body_size 50M`).
- Exclude `node_modules/`, `target/`, `dist/`, and `.git/` before zipping.

## AI Reviews Report `ai_status` Disabled or Unavailable
- By default, `AI_PROVIDER=none` runs deterministic static analysis only.
- For local Ollama: start `docker compose --profile ai up -d`, set `AI_PROVIDER=ollama`, and pull the model:
  ```bash
  docker compose exec ollama ollama pull qwen2.5-coder:7b
  ```
- For OpenAI-compatible APIs: set `AI_PROVIDER=openai`, `AI_LOCAL_ONLY=false`, and `OPENAI_API_KEY`.

## Prometheus / Grafana Not Showing Data
- Confirm backend `/actuator/prometheus` is reachable inside the Docker network (`codeguard-net`).
- Note that `infrastructure/nginx/nginx.conf` intentionally denies external access to `/actuator/prometheus`; Prometheus scrapes `backend:8080` directly.
