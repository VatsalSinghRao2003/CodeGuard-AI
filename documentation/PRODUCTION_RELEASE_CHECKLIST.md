# Production Release Checklist

Complete every item before promoting a CodeGuard AI release to production.

---

## 1. Secrets & Security Configuration

- [ ] **`JWT_SECRET`** is set to a unique, cryptographically random value (64+ characters / >= 256-bit entropy). Not reused across environments.
- [ ] **`DB_PASSWORD`** is strong, unique, and stored in your secret manager (never committed to Git).
- [ ] **`CORS_ALLOWED_ORIGINS`** is restricted to exact production frontend origins (no `*` wildcards, no `localhost`).
- [ ] **`TRUSTED_PROXIES`** is configured to match only your reverse proxy / load balancer IPs/CIDRs so rate limiting and audit IP logging cannot be spoofed.
- [ ] **`AI_LOCAL_ONLY`** is set to `true` unless external LLM egress is explicitly reviewed and approved by security/legal.
  - If `AI_PROVIDER=none`, confirm deterministic static analysis mode is expected.
  - If `AI_PROVIDER=openai` and `AI_LOCAL_ONLY=false`, confirm `OPENAI_API_KEY` is scoped and secret redaction is enabled.
- [ ] **GitHub OAuth / Webhook Secrets** (`GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `GITHUB_WEBHOOK_SECRET`) are rotated/verified if GitHub integration is enabled, or intentionally left empty when unused.
- [ ] **`GRAFANA_ADMIN_PASSWORD`** is set to a strong password if the `monitoring` profile is deployed.
- [ ] **TLS / HTTPS** is enforced at the edge load balancer or reverse proxy; HTTP redirects to HTTPS.

---

## 2. Network & Container Hardening

- [ ] PostgreSQL (`postgres`) and Redis (`redis`) are attached to the private `internal` Docker network.
- [ ] Host port bindings for `postgres` and `redis` are restricted to `127.0.0.1:` (never `0.0.0.0`).
- [ ] `security_opt: ["no-new-privileges:true"]` is active on `backend`, `frontend`, `redis`, and `nginx`.
- [ ] Resource limits (`mem_limit`, `cpus`) are configured for `backend`, `frontend`, `postgres`, and `ollama`.
- [ ] `/actuator/prometheus` is blocked from public internet access (denied in `infrastructure/nginx/nginx.conf`).
- [ ] Security scan (`Trivy FS` job in `.github/workflows/ci.yml`) has been reviewed for any new `CRITICAL` or `HIGH` vulnerabilities.

---

## 3. Database & Flyway Migrations

- [ ] A fresh pre-release PostgreSQL backup has been taken and checksum-verified (see [BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md)).
- [ ] All pending Flyway migrations have been tested against a production-like staging database copy.
- [ ] Migrations are backward-compatible or coordinated with a planned maintenance window.
- [ ] `flyway_schema_history` shows zero failed migrations prior to deploy.

---

## 4. Build, Tests & Smoke Checks

- [ ] CI pipeline (`backend-test`, `frontend-build-test`, `docker-build-check`, `security-scan`) is green on the release commit.
- [ ] Deployment config verified:
  - Docker Compose: `docker compose config` renders cleanly without missing required env vars.
  - Render/Vercel (if used): `render.yaml` and `frontend/vercel.json` environment variables are populated.
- [ ] Upload limits (`MAX_UPLOAD_SIZE_MB`, `ANALYSIS_MAX_FILES`, `ANALYSIS_MAX_FILE_SIZE_KB`) match infrastructure limits.

---

## 5. Monitoring & Observability

- [ ] `GET /actuator/health` returns `{"status":"UP"}`.
- [ ] Prometheus is scraping `/actuator/prometheus` and Grafana overview dashboard loads.
- [ ] Alerts are active for:
  - Backend health check failures / container restarts
  - Elevated HTTP 5xx error rates
  - High JVM heap usage / OOM risk
  - Database connection pool exhaustion / disk usage
  - Long-running or failing async review jobs
- [ ] Log aggregation captures structured logs with `correlationId` (`MDC`).

---

## 6. Post-Deploy Verification & Rollback Readiness

- [ ] Smoke test: login, list organizations, upload small ZIP repository, run async review, inspect findings, export PDF/SARIF report.
- [ ] Verify snapshot deletion privacy endpoint works if enabled for the release.
- [ ] Previous known-good backend and frontend image tags are recorded and available for immediate rollback.
- [ ] On-call owner has tested/confirmed rollback procedure from [BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md).
- [ ] Release notes and change log published; stakeholder sign-off recorded.
