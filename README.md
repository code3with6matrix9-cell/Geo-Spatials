# Geo-Spatials

This repository is updated for deployment on a Hostinger VPS with Dokploy. The Gallery uses Spring Boot APIs and a persistent VPS filesystem directory; it no longer calls Supabase Storage.

Deployment notes, schema checks, environment-variable names, and rollback guidance are in the [Hybrid Community Map implementation record](./docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md) (Sections 11–14) and the [Configuration Guide](./docs/CONFIGURATION.md). There is no standalone `DEPLOYMENT_GUIDE.md` in this repository.

## Services

- `frontend/`: React + Vite + Nginx.
- `backend/`: Spring Boot Java 21 API, PostgreSQL registration/gallery metadata and VPS file storage. Browser admin uses a session and CSRF; HTTP Basic remains for intended admin API clients.
- PostgreSQL: create as a separate database service in the same Dokploy project.

## Hybrid Community Map

The map serves **country and state/UT aggregate bands only**. It never exposes
individual members or member coordinates.

- As-built schema, API contracts, privacy behavior, security model, test evidence,
  local setup, environment variables, and blockers:
  [`docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md`](./docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md)
- Configuration by environment:
  [`docs/CONFIGURATION.md`](./docs/CONFIGURATION.md)
- Historical decisions:
  [`docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md`](./docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md)

## Local development

Prerequisites: Java 21, Maven 3.9+ (or `bash ./mvnw`), Node.js 22+, and a local PostgreSQL instance or Docker.

### Backend

Start a local PostgreSQL instance. The repository includes a local-development-only Compose service:

```bash
docker compose up -d postgres
```

The Compose service defines its own local database/user/password. Export matching `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` values in your shell before starting the backend. Do not reuse local Compose credentials in shared or deployed environments.

```bash
cd backend
# Export DB_URL, DB_USERNAME, DB_PASSWORD, ADMIN_USERNAME, and ADMIN_PASSWORD
# for your local environment. Do not commit these values.
mvn spring-boot:run
```

The default profile validates the database schema against the Flyway migrations. The optional `dev` profile allows local schema updates; see the [Configuration Guide](./docs/CONFIGURATION.md) before using it.

### Frontend

```bash
cd frontend
npm ci
npm run dev
```

The frontend defaults to `http://localhost:8080` for local API calls. Copy `frontend/.env.example` to `frontend/.env` only when overriding `VITE_API_BASE_URL` or `VITE_MAP_STYLE_URL`. Open `http://localhost:5173/map`.

Enable `MAP_DEMO_DATA_ENABLED=true` only for local synthetic demos, never in production.

## Tests

```bash
cd backend && mvn -B test
cd frontend && npm test
cd frontend && npm run build
```

Backend Testcontainers tests require Docker. With Docker Desktop or Colima:

```bash
cd backend && ./scripts/test-with-testcontainers.sh -B test
```

The Compose database is for local development only; Testcontainers creates isolated throwaway PostgreSQL databases for tests.

The map is **not production-ready**. Dataset licensing and provenance approval,
existing-database schema inventory and migration rehearsal, approved SMTP
configuration if consent email is required, deployment-specific session/CORS/
trusted-proxy settings, and security, privacy, legal, load, and operational
sign-off remain outstanding. The cache and rate limiter are in-memory and
single-instance only; automated tests do not establish production readiness.

## Important

Set the real `DB_PASSWORD`, `ADMIN_PASSWORD`, `DB_URL`, and other deployment values in Dokploy or the platform secret/environment settings, not in Git. See the [Configuration Guide](./docs/CONFIGURATION.md) for the development, testing, and production split. Create the VPS bind-mount directory `/var/lib/geospatials/uploads` and mount it to `/app/uploads` in the backend application.
