# Backup and Recovery Guide

This guide covers PostgreSQL backup/restore procedures, retention policies, privacy snapshot deletion, rollback steps, and recovery verification for CodeGuard AI.

---

## 1. PostgreSQL Backups (`pg_dump`)

CodeGuard AI stores organizations, repositories, review runs, findings, audit logs, quality policies, and optional review file snapshots in PostgreSQL 16 (`pgvector/pgvector:pg16`).

### 1.1 Docker Compose Backup

Create a compressed custom-format dump (recommended because it supports parallel restore and selective table restoration):

```bash
mkdir -p backups
TIMESTAMP=$(date -u +%Y%m%dT%H%M%SZ)

docker compose exec -T postgres pg_dump \
  -U "${DB_USERNAME:-codeguard}" \
  -d "${POSTGRES_DB:-codeguard}" \
  --format=custom \
  --compress=9 \
  --no-owner \
  --no-privileges \
  > "backups/codeguard_${TIMESTAMP}.dump"
```

Generate a checksum to verify integrity later:

```bash
sha256sum "backups/codeguard_${TIMESTAMP}.dump" > "backups/codeguard_${TIMESTAMP}.dump.sha256"
```

### 1.2 Direct / Managed PostgreSQL Backup

When running against a managed database (e.g., Render Postgres, RDS, Neon):

```bash
pg_dump "$DATABASE_URL" \
  --format=custom \
  --compress=9 \
  --no-owner \
  --no-privileges \
  --file="backups/codeguard_${TIMESTAMP}.dump"
```

### 1.3 Automated Scheduled Backups (Cron Example)

```cron
0 2 * * * cd /opt/codeguard && /bin/bash -c 'source .env && docker compose exec -T postgres pg_dump -U "$DB_USERNAME" -d "$POSTGRES_DB" -Fc -Z 9 > backups/codeguard_$(date -u +\%Y\%m\%dT\%H\%M\%SZ).dump'
```

Store encrypted off-host copies in object storage (S3, GCS, R2, or encrypted NAS) with server-side encryption enabled.

---

## 2. PostgreSQL Restore (`pg_restore`)

### 2.1 Verify Backup Integrity Before Restoring

```bash
sha256sum -c backups/codeguard_<TIMESTAMP>.dump.sha256
pg_restore --list backups/codeguard_<TIMESTAMP>.dump | head -n 40
```

### 2.2 Restore into Docker Compose

Stop write traffic to prevent inconsistent state:

```bash
docker compose stop backend frontend
```

Restore cleanly into the database:

```bash
cat backups/codeguard_<TIMESTAMP>.dump | docker compose exec -T postgres pg_restore \
  -U "${DB_USERNAME:-codeguard}" \
  -d "${POSTGRES_DB:-codeguard}" \
  --clean \
  --if-exists \
  --no-owner \
  --no-privileges \
  --single-transaction
```

Restart the application services:

```bash
docker compose start backend frontend
```

### 2.3 Restore into a Fresh Instance (Disaster Recovery)

```bash
createdb -h "$DB_HOST" -U "$DB_USERNAME" "$DB_NAME"
pg_restore \
  -h "$DB_HOST" \
  -U "$DB_USERNAME" \
  -d "$DB_NAME" \
  --no-owner \
  --no-privileges \
  --single-transaction \
  backups/codeguard_<TIMESTAMP>.dump
```

---

## 3. Retention Policies

| Data Type | Recommended Retention | Notes |
| --- | --- | --- |
| Daily DB backups | 14 days | Automated `pg_dump` custom format |
| Weekly DB backups | 8 weeks | Sunday snapshot promoted to long-term storage |
| Monthly DB backups | 12 months | First-of-month archive for compliance/audit |
| Review file snapshots | Per org policy (purge on request) | Delete via snapshot deletion API when source code must not remain stored |
| Analysis temp files (`analysis_tmp`) | Ephemeral | Automatically cleaned up after each review job completes |
| Prometheus TSDB | 15 days | Configured via `--storage.tsdb.retention.time=15d` in `docker-compose.yml` |
| Audit logs | 12–36 months | Retain per organizational compliance requirements |

Example pruning command for local daily backups older than 14 days:

```bash
find backups/ -name "codeguard_*.dump*" -mtime +14 -delete
```

---

## 4. Snapshot Deletion API (Privacy & Data Minimization)

CodeGuard AI stores file snapshots for completed reviews to power the interactive code workspace and recheck workflows. To honor privacy or right-to-be-forgotten requests without deleting the review findings or audit trail, purge the stored source snapshots via the review snapshot deletion endpoint:

```bash
curl -X DELETE "https://<host>/api/v1/reviews/<REVIEW_ID>/snapshots" \
  -H "Authorization: Bearer <ACCESS_TOKEN>"
```

Expected behavior:
- Requires an authenticated user with sufficient organization role permissions.
- Removes stored file snapshot contents associated with `<REVIEW_ID>` while keeping review metadata and audit logs intact.
- Records the deletion action in the audit log with correlation ID tracking.

---

## 5. Rollback Steps

### 5.1 Application Image Rollback

1. Identify the last known-good image tag or Git commit.
2. Redeploy the previous container version:
   ```bash
   docker compose pull backend frontend  # or checkout previous tag and rebuild
   docker compose up -d --no-deps backend frontend
   ```
3. Confirm `/actuator/health` reports `UP`.

### 5.2 Database Migration Rollback

Flyway migrations are forward-only by design:
1. If a newly deployed migration fails or introduces a breaking schema issue, stop the `backend` container immediately.
2. Restore the pre-release `pg_dump` backup using Section 2.
3. Roll back the `backend` image to the previous release tag.
4. Start `backend` and verify Flyway schema validation passes on startup.

---

## 6. Recovery Verification Checklist

- [ ] `docker compose ps` shows `postgres`, `backend`, and `frontend` healthy.
- [ ] `curl -sf http://localhost:8080/actuator/health` returns `{"status":"UP"}`.
- [ ] Database tables and Flyway history (`flyway_schema_history`) match expected version.
- [ ] Authentication works (`POST /api/v1/auth/login` returns access and refresh tokens).
- [ ] Existing organizations, repositories, and recent review runs are readable.
- [ ] Triggering a smoke-test review completes and produces deterministic findings.
- [ ] Prometheus target scraping `/actuator/prometheus` is `UP` (if monitoring profile is enabled).
- [ ] Audit log entries record recovery/admin actions properly.
