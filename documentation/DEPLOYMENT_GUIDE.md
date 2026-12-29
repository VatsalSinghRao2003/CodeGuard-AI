# Deployment Guide

## 1. Prerequisites
- Docker Engine 24+ and Docker Compose v2+
- A populated `.env` file copied from `.env.example`

## 2. Required Production Secrets

In `.env`:
```env
DB_PASSWORD=<strong-random-password>
JWT_SECRET=<cryptographically-random-64+-char-secret>
```
If enabling the `monitoring` profile, also set:
```env
GRAFANA_ADMIN_PASSWORD=<strong-random-password>
```

## 3. Core Deployment (PostgreSQL + pgvector, Backend, Frontend)
```bash
docker compose up -d --build
```
Verify health:
```bash
docker compose ps
curl http://localhost:8080/actuator/health
```

## 4. Optional Profiles

| Profile | Services | Purpose |
| --- | --- | --- |
| `redis` | `redis` | Optional cache/session backing |
| `ai` | `ollama` | Local LLM inference (`qwen2.5-coder:7b`) |
| `proxy` | `nginx` | Reverse proxy on port 80 with security headers & 50M upload limit |
| `monitoring` | `prometheus`, `grafana` | Scrapes `/actuator/prometheus`; dashboards on port 3001 |

Example:
```bash
docker compose --profile proxy --profile monitoring up -d --build
```

## 5. Production Hardening Checklist
- Run behind TLS (terminate HTTPS at your load balancer or extend `infrastructure/nginx/nginx.conf`).
- Keep `AI_LOCAL_ONLY=true` unless cloud LLM egress is explicitly approved.
- Keep `/actuator/prometheus` blocked from public networks (already denied in `nginx.conf`).
- Back up the `postgres_data` volume regularly.
- Monitor JVM heap, HTTP 5xx ratio, and review duration via Grafana dashboard `infrastructure/grafana/dashboards/codeguard-overview.json`.
