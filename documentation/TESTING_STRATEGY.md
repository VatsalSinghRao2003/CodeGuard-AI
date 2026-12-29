# Testing Strategy

CodeGuard AI uses a layered verification strategy automated in GitHub Actions (`.github/workflows/ci.yml`).

## Test Pyramid

| Layer | Scope | Tooling |
| --- | --- | --- |
| **Backend Unit & Integration** | Auth, RBAC, services, controllers, Flyway migrations, static analysis rules | JUnit 5, Spring Boot Test, Spring Security Test, H2 |
| **Frontend Build & Tests** | TypeScript/Vite bundling and component/unit tests | `npm ci`, `npm run build`, `npm test` |
| **Static Analysis Benchmark** | Recall/precision evaluation against intentionally flawed fixtures | `benchmark/` + `benchmark/expected-findings/benchmark-manifest.json` |
| **Container Build Check** | Multi-stage Docker image builds for backend and frontend | Docker Buildx in CI |

## Running Tests Locally

### Backend
```bash
cd backend
mvn -B test
```

### Frontend
```bash
cd frontend
npm ci && npm run build && npm test --if-present
```

## Benchmark Fixtures

The `benchmark/` directory contains intentionally flawed sample code with placeholder credentials (never real secrets) and a ground-truth manifest:
- `benchmark/buggy-java/InsecureUserController.java`
- `benchmark/buggy-java/OrderProcessorService.java`
- `benchmark/buggy-python/app_service.py`
- `benchmark/buggy-javascript/client.ts`
- `benchmark/expected-findings/benchmark-manifest.json`

Use these fixtures to evaluate rule coverage and detect regressions without external repositories.
