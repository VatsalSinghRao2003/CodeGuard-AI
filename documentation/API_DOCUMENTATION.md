# API Documentation

The backend exposes a versioned REST API under `/api/v1` with interactive OpenAPI 3 / Swagger UI documentation:

- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **Actuator Health:** `http://localhost:8080/actuator/health`
- **Prometheus Metrics:** `http://localhost:8080/actuator/prometheus` (internal only; blocked in `infrastructure/nginx/nginx.conf`)

## Authentication

Protected endpoints require a Bearer JWT access token:
```http
Authorization: Bearer <access_token>
```
- Access token lifetime defaults to 15 minutes (`JWT_ACCESS_EXPIRATION_MS=900000`).
- Refresh token lifetime defaults to 7 days (`JWT_REFRESH_EXPIRATION_MS=604800000`).
- Refresh tokens are stored hashed (`token_hash`) in `refresh_tokens` and rotated on refresh.

## Standard Response Envelope

Endpoints return structured responses via `ApiResponse<T>` with consistent success/error semantics and no leaked stack traces (`server.error.include-message: never`, `include-stacktrace: never`).

## Primary Endpoint Groups

| Group | Prefix | Purpose |
| --- | --- | --- |
| Auth | `/api/v1/auth` | Register, login, refresh token, logout, current user |
| Organizations | `/api/v1/organizations` | Create/list orgs, manage members & roles |
| Repositories | `/api/v1/repositories` | Register repositories, upload ZIP archives, inspect metadata |
| Reviews | `/api/v1/reviews` | Trigger reviews, poll progress/status, view findings & export PDF |
| Policies | `/api/v1/policies` | Configure quality gate thresholds & blocking rules |
| Notifications | `/api/v1/notifications` | List and mark user notifications as read |
| Audit | `/api/v1/audit` | Query organization audit trail (privileged roles) |
| Integrations | `/api/v1/integrations/github` | Status check and optional GitHub webhook receiver |

## Correlation IDs

Requests accept or generate a correlation ID (`CorrelationIdFilter`) which is logged in MDC (`[%X{correlationId:-none}]`) and recorded in `audit_logs.correlation_id`.
