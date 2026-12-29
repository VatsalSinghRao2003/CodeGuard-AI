# Contributing Guide

Thank you for contributing to CodeGuard AI!

## Branching & Pull Requests

1. Create a focused feature or fix branch from `main` (e.g., `feat/python-rule-check`, `fix/zip-timeout`).
2. Keep pull requests small, cohesive, and aligned with existing module boundaries.
3. Ensure CI checks pass before requesting review:
   - Backend: `mvn -B test`
   - Frontend: `npm ci && npm run build && npm test --if-present`
   - Docker image builds

## Coding Standards

- **Java 21 / Spring Boot 3.5:**
  - Prefer constructor injection over field injection.
  - Keep controllers thin; place business logic in service classes.
  - Use `@Valid` on request payloads and return `ApiResponse<T>` consistently.
  - Use SLF4J structured logging—never `System.out.println`.
  - Never hardcode secrets or credentials; reference environment variables via `CodeGuardProperties`.
- **Database Migrations:**
  - Never edit an already-applied Flyway migration (`V1__initial_schema.sql`).
  - Add new migrations sequentially (`V2__...sql`) and keep them compatible with both PostgreSQL 16 and H2 PostgreSQL mode where possible.
- **Security & Privacy:**
  - Pass code snippets through `SecretRedactor` before logging, persisting evidence, or invoking LLMs.
  - Only add placeholder credentials in tests or `benchmark/` fixtures (clearly marked `NOT_REAL`).

## Documentation

Update relevant files under `documentation/` when adding endpoints, schema tables, environment variables, or architectural changes.
