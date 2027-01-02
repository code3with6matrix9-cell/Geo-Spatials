# Geo-Spatials

This repository is updated for deployment on a Hostinger VPS with Dokploy. The Gallery uses Spring Boot APIs and a persistent VPS filesystem directory; it no longer calls Supabase Storage.

Deployment notes, schema checks, environment-variable names, and rollback guidance are in the [Hybrid Community Map implementation record](./docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md) (Sections 11–14) and the [Configuration Guide](./docs/CONFIGURATION.md). There is no standalone `DEPLOYMENT_GUIDE.md` in this repository.

## Services

- `frontend/`: React + Vite + Nginx.
- `backend/`: Spring Boot Java 21 API, PostgreSQL registration/gallery metadata and VPS file storage. Browser admin uses a session and CSRF; HTTP Basic remains for intended admin API clients.
- PostgreSQL: create as a separate database service in the same Dokploy project.

## V2 Public Discovery Map

The `/map` route is a Google Maps JavaScript API discovery experience for
verified V2 profiles that explicitly opt in to `mapVisible`. It shows only
backend-derived state/country approximations from canonical geography data and
never private exact coordinates, contact details, or internal identifiers.
Google Maps is loaded through `@vis.gl/react-google-maps` using the frontend
build variable `VITE_GOOGLE_MAPS_API_KEY`; if the key is missing, the map shows
a configuration error.

- V2 map schema, privacy rules, API contracts, Google Maps setup, and UX:
  [`docs/V2_PUBLIC_MAP.md`](./docs/V2_PUBLIC_MAP.md)
- Configuration by environment:
  [`docs/CONFIGURATION.md`](./docs/CONFIGURATION.md)
- Legacy aggregate-only map implementation record (historical; `/api/v1/map/**`
  endpoints remain for compatibility but `/map` no longer calls them):
  [`docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md`](./docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md)
- Historical aggregate-map decisions:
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

The frontend defaults to `http://localhost:8080` for local API calls. Copy
`frontend/.env.example` to `frontend/.env` to set `VITE_GOOGLE_MAPS_API_KEY`
(required to render the Google Map) or override `VITE_API_BASE_URL`. The key is
browser-visible and must be restricted in Google Cloud to Maps JavaScript API
and your allowed HTTP referrers; never commit a real key. Open
`http://localhost:5173/map`.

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

The map features are **not automatically production-ready**. Google Maps
billing and restricted-key configuration, database migration rehearsal,
dataset licensing and provenance approval, approved SMTP configuration if
consent or verification email is required, deployment-specific session/CORS/
trusted-proxy settings, and security, privacy, legal, load, and operational
sign-off remain outstanding. The cache and rate limiter are in-memory and
single-instance only; automated tests do not establish production readiness.

## Important

Set the real `DB_PASSWORD`, `ADMIN_PASSWORD`, `DB_URL`, and other deployment values in Dokploy or the platform secret/environment settings, not in Git. See the [Configuration Guide](./docs/CONFIGURATION.md) for the development, testing, and production split. Create the VPS bind-mount directory `/var/lib/geospatials/uploads` and mount it to `/app/uploads` in the backend application.
