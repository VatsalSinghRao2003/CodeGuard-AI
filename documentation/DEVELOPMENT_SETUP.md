# Development Setup

## Prerequisites

- **Java 21** (Eclipse Temurin recommended)
- **Maven 3.9+**
- **Node.js 20+** and **npm**
- Optional: **Docker Desktop** (for PostgreSQL + pgvector, Ollama, Redis, or Prometheus/Grafana)

## 1. Environment Variables

```bash
cp .env.example .env
```
For standalone local dev, the defaults work out of the box (`SPRING_PROFILES_ACTIVE=dev`, `AI_PROVIDER=none`, embedded H2 database).

## 2. Backend (Spring Boot 3.5)

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
- API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Health: `http://localhost:8080/actuator/health`
- Database file: `./backend/data/codeguard-dev` (Flyway runs `V1__initial_schema.sql` automatically)

## 3. Frontend (React + Vite)

```bash
cd frontend
npm ci
npm run dev
```
- UI: `http://localhost:5173`
- Connects to `VITE_API_BASE_URL` (default `http://localhost:8080/api/v1`)

## 4. Optional Local PostgreSQL Only

```bash
docker compose up -d postgres
```
Then run the backend with `-Dspring-boot.run.profiles=prod` and set `DB_PASSWORD` / `JWT_SECRET` in your environment.

## 5. Useful Commands

| Task | Command |
| --- | --- |
| Backend tests | `cd backend && mvn -B test` |
| Backend package | `cd backend && mvn -B -DskipTests clean package` |
| Frontend build | `cd frontend && npm run build` |
| Frontend tests | `cd frontend && npm test --if-present` |
