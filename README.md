# Geo-Spatials

This repository is updated for deployment on a Hostinger VPS with Dokploy. The Gallery uses Spring Boot APIs and a persistent VPS filesystem directory; it no longer calls Supabase Storage.

Read [`DEPLOYMENT_GUIDE.md`](./DEPLOYMENT_GUIDE.md) before deploying. It includes the Dokploy service setup, SFTP/FileZilla directory layout, PostgreSQL configuration, environment variables, domain setup, API checks and website verification.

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
- Historical decisions:
  [`docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md`](./docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md)

Quick local run:

```bash
# backend (requires PostgreSQL)
cd backend && mvn spring-boot:run

# frontend
cd frontend && npm install && npm run dev
```

Open `http://localhost:5173/map`. Enable `MAP_DEMO_DATA_ENABLED=true` only for
local synthetic demos, never in production.

Tests:

```bash
cd backend && mvn -B test
cd frontend && npm test
cd frontend && npm run build
```

Backend Testcontainers tests require Docker. With Docker Desktop or Colima:

```bash
cd backend && ./scripts/test-with-testcontainers.sh -B test
```

To run a local PostgreSQL 18 database for application development:

```bash
docker compose up -d postgres
```

The database is available on `localhost:5432` with database/user/password
`geospatials`. This Compose database is for local development; Testcontainers
creates isolated throwaway PostgreSQL databases for tests.

The map is **not production-ready**. Dataset licensing and provenance approval,
existing-database schema inventory and migration rehearsal, approved SMTP
configuration if consent email is required, deployment-specific session/CORS/
trusted-proxy settings, and security, privacy, legal, load, and operational
sign-off remain outstanding. The cache and rate limiter are in-memory and
single-instance only; automated tests do not establish production readiness.

## Important

Set the real `DB_PASSWORD`, `ADMIN_PASSWORD`, `DB_URL` and other deployment values in Dokploy, not in Git. Create the VPS bind-mount directory `/var/lib/geospatials/uploads` and mount it to `/app/uploads` in the backend application.
