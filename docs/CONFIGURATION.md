# Configuration Guide

This guide separates development, testing, and production configuration. It documents environment-variable names and behavior only; do not commit real values, `.env` files, credentials, or private data.

## Configuration files and modes

| File | Mode | Notes |
|---|---|---|
| `backend/src/main/resources/application.yml` | Primary/default configuration | Used for local and deployed runs. `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` resolve from environment variables; their YAML fallbacks are blank. Uses `DDL_AUTO=validate`, Flyway, and `SESSION_COOKIE_SECURE=true` by default. |
| `backend/src/main/resources/application-dev.yml` | Optional explicit local development profile (`SPRING_PROFILES_ACTIVE=dev`) | Contains local-only fallbacks matching the Compose PostgreSQL service and defaults Hibernate to `update`; it is not required for local runs and must never be used against a deployed database. |
| `backend/src/test/resources/application-test.yml` | Backend test profile (`SPRING_PROFILES_ACTIVE=test`) | Supplies synthetic non-production admin/test values and a deterministic test-only OTP HMAC secret. The outbox scheduler is disabled during tests. Testcontainers integration/migration tests supply their own disposable datasource dynamically; no production database is used. |
| `docker-compose.yml` | Local development database | Starts a local PostgreSQL 18 container with local-only development credentials. The backend does not automatically inherit these values; set matching `DB_*` environment variables explicitly. Not production configuration. |
| `.env.example` | Deployment template | Lists backend/deployment variable names with placeholder values. Replace placeholders in the platform environment/secret settings; never commit the resulting `.env`. |
| `frontend/.env.example` | Local frontend development | Example local values for `VITE_API_BASE_URL` and the browser-visible `VITE_GOOGLE_MAPS_API_KEY` (blank placeholder). Copy to gitignored `frontend/.env` and supply a restricted key; production values are Docker build arguments. |

### Production fail-closed validation

Outside the explicit `dev` profile, startup fails before DataSource/Flyway/security beans are created when:

- `DB_URL` is blank or is not a PostgreSQL JDBC URL, or `DB_USERNAME`/`DB_PASSWORD` is blank. The blank YAML fallback does not skip validation.
- `DB_USERNAME` or `DB_PASSWORD` is a known default (`postgres`, `geospatials`) for a non-loopback database. Known database defaults are permitted only when the parsed JDBC URL points to a loopback host; that exception does not disable other validation.
- `ADMIN_USERNAME` is blank or a known default (`admin`, `dev-admin`), or `ADMIN_PASSWORD` is blank, a known default (`local-only-change-this-password`, `dev-local-admin-password-change-me`), or shorter than 16 characters.
- `SESSION_COOKIE_SECURE` is explicitly `false`. It defaults to `true`.

Supply production credentials from environment variables or the deployment secret store. The error messages name the setting but do not echo secret values.

## Development

### Backend

```bash
docker compose up -d postgres

cd backend
DB_URL=jdbc:postgresql://localhost:5432/geospatials \
DB_USERNAME=geospatials \
DB_PASSWORD=geospatials \
ADMIN_USERNAME=local-operator \
ADMIN_PASSWORD='replace-with-your-own-unique-password-of-at-least-16-chars' \
./mvnw spring-boot:run
```

The primary `application.yml` is used without activating a profile. Its `${DB_URL:}`, `${DB_USERNAME:}`, and `${DB_PASSWORD:}` placeholders use the corresponding environment variable when supplied and otherwise resolve to blank, which the validator rejects. Local loopback PostgreSQL may use the Compose database credentials shown above without enabling the `dev` profile. Administrator credentials must still be supplied, must not be known defaults, and the password must be at least 16 characters. The session cookie remains secure by default. `application-dev.yml` remains an optional profile for its separate local-only settings; it is not needed for this setup. Never use `SPRING_PROFILES_ACTIVE=dev` or `DDL_AUTO=update` against a deployed database.

### Frontend

```bash
cd frontend
cp .env.example .env   # set VITE_GOOGLE_MAPS_API_KEY for the Google Map
npm ci
npm run dev
```

Open `http://localhost:5173/map`. Without `VITE_GOOGLE_MAPS_API_KEY`, the rest
of the page loads and the map area shows a clear configuration error rather
than crashing. See [V2 Public Discovery Map](./V2_PUBLIC_MAP.md) for Google
Cloud key restrictions and privacy behavior.

## Testing

Backend unit tests and Docker-backed Testcontainers integration/migration tests:

```bash
cd backend && mvn -B test
# With Docker Desktop or Colima available:
cd backend && ./scripts/test-with-testcontainers.sh -B test
```

Testcontainers tests use `@Testcontainers(disabledWithoutDocker = true)` and are skipped when no Docker daemon is available. Check the Maven summary for the actual executed/skipped counts and do not report PostgreSQL coverage as executed unless the Docker-backed tests actually ran. The V2 verification PostgreSQL tests use a disposable container, synthetic test credentials, and in-memory email doubles; they never contact real SMTP.

Frontend tests and production build require installed dependencies first:

```bash
cd frontend && npm ci
cd frontend && npm test
cd frontend && npm run build
```

Do not run frontend tests or builds with missing `node_modules` and report them as verified.

## Production

- Build the backend with `backend/Dockerfile` and the frontend with `frontend/Dockerfile`.
- Supply all database, administrator, session, CORS, mail, and map settings through the deployment platform's environment/secret configuration. Do not rely on local fallback values.
- Keep `DDL_AUTO=validate`, `FLYWAY_ENABLED=true`, and `FLYWAY_BASELINE_ON_MIGRATE=false` unless a rehearsed migration plan says otherwise.
- Use HTTPS and keep `SESSION_COOKIE_SECURE=true`, exact `CORS_ALLOWED_ORIGINS`, and `MAP_TRUSTED_PROXIES` for the deployment topology.
- Keep `MAP_DEMO_DATA_ENABLED=false` and `GEO_IMPORT_ENABLED=false` unless an approved import is being performed.
- Keep `CONSENT_EMAIL_ENABLED=false` unless an approved SMTP provider is configured; keep `CONSENT_ALLOW_MANUAL_DELIVERY=false` in production.
- Mount persistent upload storage at `STORAGE_LOCATION` (default `/app/uploads`). The map cache and IP rate limiter are in-memory and single-instance only.
- Keep `APP_EMAIL_V2_ENABLED=false` until approved Gmail SMTP credentials are configured. This is the default and safe for disabled operation; see [V2 email verification configuration](#v2-email-verification-configuration) for exact disabled, secret, TLS, outbox, and rate-limit behavior.
- Flyway V7 creates the V2 identity and email-verification tables/indexes, V8 adds the durable email outbox table/constraints, V9 adds V2 profiles, and V10 adds additive public-map visibility/approximation columns, constraints, and partial indexes to `user_profiles`; an incompatible pre-existing table or index with the same name makes migration fail rather than silently bypassing required constraints. Rehearse migrations on a disposable PostgreSQL database before deployment; do not run migrations against production as part of tests. Do not modify existing migrations.
- If multiple application instances run, configure a shared edge/WAF or distributed rate limiter; in-process verification and public-map rate-limit counters are per instance. The public-map rate limit environment variables apply to legacy aggregate reads and the V2 public map endpoints. The outbox uses conditional row claiming so workers can run across instances safely, but delivery retries are at-least-once under crash/claim-recovery conditions.
- Build the frontend with a browser-visible `VITE_GOOGLE_MAPS_API_KEY` restricted in Google Cloud to Maps JavaScript API and the appropriate HTTP referrers, with billing/quota configured. The key is never read by the backend. Missing keys show a map configuration error; keys rejected by Google show an unavailable state.
- See [V2_PUBLIC_MAP.md](./V2_PUBLIC_MAP.md) for the V2 discovery map and [HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md](./HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md) Sections 12–13 for the legacy aggregate map variable reference, deployment notes, and rollback guidance.

## V2 public discovery map configuration

- **Frontend build key:** `VITE_GOOGLE_MAPS_API_KEY` is read only by `frontend/src/config/googleMaps.js` via `import.meta.env`. Vite embeds it at build time; supply it in local `frontend/.env`, as the `frontend/Dockerfile` build argument, or in the deployment platform's frontend build settings. Changing it requires a frontend rebuild.
- **Key restrictions:** Enable Maps JavaScript API and billing in Google Cloud, restrict the key to Maps JavaScript API only, and add HTTP referrer restrictions for the exact frontend origins. This is a browser-visible public key, not a backend secret; never commit a real value or reuse a server key.
- **Missing/rejected key behavior:** With no key, the map panel shows `<MapConfigurationError>` naming `VITE_GOOGLE_MAPS_API_KEY` while the rest of the map page still renders. If Google rejects initialization, the map shows an unavailable state with remediation guidance.
- **Backend:** No Google Maps key or additional map-api secret is needed in backend runtime configuration. The V2 public endpoints use the existing `MAP_RATE_LIMIT_PER_MINUTE`, `MAP_RATE_LIMIT_PER_HOUR`, `MAP_TRUSTED_PROXIES`, and in-memory limiter settings described below.
- **Privacy/eligibility:** Only verified, profile-complete V2 accounts whose owners explicitly enable the separate `mapVisible` profile setting and whose state/country approximation resolves to a valid canonical representative point are exposed. Public coordinates are backend-derived at profile save and never use private exact coordinates. See [V2_PUBLIC_MAP.md](./V2_PUBLIC_MAP.md).

## V2 email verification configuration

### API behavior and account-enumeration resistance

- While `APP_EMAIL_V2_ENABLED=false`, both registration and resend return the same generic `503` `ApiResponse` (`"Email delivery is temporarily unavailable. Please try again later."`) for every valid request before any account lookup or database write. No email delivery is claimed and no symmetry-breaking account lookup occurs.
- With delivery enabled, registration always returns `202 Accepted` with a generic conditional message (`"If this email can be registered, a verification code will be sent."`) and `data: null`, whether the normalized email is new, already registered, or concurrently raced. It no longer returns a user-specific `RegistrationResponse`/`201`; this is an intentional API contract change required to remove account enumeration. Password hashing occurs before the duplicate lookup for both cases, while creation adds a small database-write cost; the response shape/status remains identical.
- With delivery enabled, resend returns the same generic `200` `ApiResponse` for unknown, already-verified, throttled, and eligible accounts with conditional wording (`"will be sent"`), never claiming immediate delivery or account existence. Resend never reveals SMTP failures synchronously.
- Registration and resend persist account/token changes and one durable outbox row in the same database transaction. Rows contain no plaintext OTP: the token starts with a non-verifiable placeholder hash. After commit, the scheduled outbox worker claims a row, generates the six-digit OTP, updates the token hash, sends SMTP outside the transaction, and records the delivery result. Resend/verification/revocation cancel unfinished outbox rows.
- SMTP failures leave the account unverified and the token active; the outbox retries with bounded backoff (30s, 60s, 120s, 240s; maximum 5 attempts, then `DEAD` and active token revocation). Stale `PROCESSING` claims are recovered after two minutes. An account affected by unavailable SMTP remains recoverable through resend once delivery works. Provider/email exceptions are sanitized and never expose recipients, OTPs, hashes, passwords, or provider details.
- Outbox tuning: `APP_EMAIL_V2_OUTBOX_SCHEDULER_ENABLED` (default `true`), `APP_EMAIL_V2_OUTBOX_POLL_INTERVAL_MS` (default `5000`), and `APP_EMAIL_V2_OUTBOX_BATCH_SIZE` (default `20`). The test profile sets scheduler enabled to `false`; tests/operational tooling can invoke the worker directly.

### SMTP

When enabled, V2 SMTP requires Gmail authentication (`smtp.gmail.com`), mandatory STARTTLS, SMTP server identity checking (`mail.smtp.ssl.checkserveridentity=true`), and separate connection/read/write timeouts. Never enable with placeholder or weak values.

### OTP HMAC secret

`APP_VERIFICATION_OTP_HMAC_SECRET` is a dedicated secret used for token-specific HMAC-SHA256 hashing. Supply **canonical standard Base64** (no whitespace, padded as required by standard Base64) that decodes to **at least 32 cryptographically random bytes**. The decoded bytes, not the raw UTF-8 text of the configuration string, are used as the HMAC key. Generate directly into the deployment secret store without committing or printing it, for example:

```bash
openssl rand -base64 32
```

Malformed or non-canonical Base64, URL-safe alphabets, whitespace, values shorter than 32 decoded bytes, obviously repetitive/low-diversity or predictable values, placeholder markers, and values reusing the SMTP password (including case/whitespace variations) are rejected. A secret is required whenever `APP_EMAIL_V2_ENABLED=true`; if it is missing, malformed, or weak, startup fails safely without echoing the value. When delivery is disabled and no secret is configured, startup remains functional by generating an ephemeral process-local 32-byte key (OTP hashes are not stable across restarts); if a value is configured even while disabled, it is validated.

**Token invalidation note:** earlier code interpreted the configured text as raw UTF-8 bytes. The strict Base64 format and decoded-byte key interpretation change hash output; changing to this format/key invalidates any outstanding verification tokens. Plan deployments so existing unverified users can request a fresh code (resend) after switching keys.

### V2 IP rate limits

`APP_VERIFICATION_RATE_LIMIT_REGISTRATION_PER_MINUTE` (default `10`), `APP_VERIFICATION_RATE_LIMIT_VERIFY_PER_MINUTE` (default `30`), and `APP_VERIFICATION_RATE_LIMIT_RESEND_PER_MINUTE` (default `20`) control independent in-memory sliding one-minute windows for the V2 registration, OTP verification, and resend endpoints. Matching uses exact Spring MVC paths with the configured context path stripped; trailing-slash variants are not matched, matching Spring MVC behavior.

Client IP resolution ignores `X-Forwarded-For` unless the immediate peer matches the exact `MAP_TRUSTED_PROXIES` IP/CIDR allowlist. Multiple `X-Forwarded-For` header lines are combined in wire order, the right-most untrusted hop is selected, and malformed/blank forwarded chains fall back safely to the trusted peer address instead of bypassing limits. Invalid trusted-proxy configuration fails fast at startup.

The tracked bucket map is bounded by `APP_VERIFICATION_RATE_LIMIT_MAX_BUCKETS` (default `10000`). Expired idle buckets are removed opportunistically; when capacity is full and no expired bucket can be reclaimed, new clients fail closed with `429` and `Retry-After` rather than evicting existing buckets. Rate-limited responses use the V2 `ApiResponse` format with HTTP `429`, `Retry-After`, and no account-existence detail.

These counters are per application instance only. In a multi-instance deployment, the effective limit scales with the number of instances; use a shared edge/WAF or distributed limiter for globally consistent limits. The database-backed per-token five-attempt limit and per-account resend history limit remain in force as defense in depth; per-account resend throttling returns the same generic response as an unknown account to avoid account enumeration.

## Environment-variable names (no values)

### Backend: datasource and Flyway

`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `PORT`, `DDL_AUTO`, `FLYWAY_ENABLED`, `FLYWAY_BASELINE_ON_MIGRATE`, `FLYWAY_BASELINE_VERSION`, `FLYWAY_BASELINE_DESCRIPTION`, `FLYWAY_VALIDATE_ON_MIGRATE`.

### Backend: administrator session and storage

`ADMIN_USERNAME`, `ADMIN_PASSWORD`, `SESSION_TIMEOUT`, `SESSION_COOKIE_NAME`, `SESSION_COOKIE_SECURE`, `SESSION_COOKIE_HTTP_ONLY`, `SESSION_COOKIE_SAME_SITE`, `CORS_ALLOWED_ORIGINS`, `STORAGE_LOCATION`.

### Backend: Hybrid Community Map

`MAP_CACHE_TTL_SECONDS`, `MAP_RATE_LIMIT_PER_MINUTE`, `MAP_RATE_LIMIT_PER_HOUR`, `MAP_TRUSTED_PROXIES`, `MAP_DEMO_DATA_ENABLED`.

### Backend: geography import

`GEO_IMPORT_ENABLED`, `GEO_IMPORT_MAX_FILE_BYTES`, `GEO_IMPORT_MAX_FEATURES`, `GEO_IMPORT_FILE`, `GEO_IMPORT_PROVIDER`, `GEO_IMPORT_DATASET`, `GEO_IMPORT_VERSION`, `GEO_IMPORT_COUNTRY_ISO2`, `GEO_IMPORT_CHECKSUM`, `GEO_IMPORT_LICENSE_ID`, `GEO_IMPORT_LICENSE_URL`, `GEO_IMPORT_ATTRIBUTION`, `GEO_IMPORT_ARTIFACT_URL`.

### Backend: consent links and SMTP

`CONSENT_EMAIL_ENABLED`, `CONSENT_ALLOW_MANUAL_DELIVERY`, `CONSENT_PUBLIC_BASE_URL`, `CONSENT_EMAIL_FROM`, `CONSENT_EMAIL_SUBJECT`, `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`.

### Backend: V2 email verification

`APP_EMAIL_V2_ENABLED`, `APP_EMAIL_V2_HOST`, `APP_EMAIL_V2_PORT`, `APP_EMAIL_V2_USERNAME`, `APP_EMAIL_V2_PASSWORD`, `APP_EMAIL_V2_FROM_ADDRESS`, `APP_EMAIL_V2_FROM_NAME`, `APP_EMAIL_V2_CONNECTION_TIMEOUT`, `APP_EMAIL_V2_READ_TIMEOUT`, `APP_EMAIL_V2_WRITE_TIMEOUT`, `APP_EMAIL_V2_OUTBOX_SCHEDULER_ENABLED`, `APP_EMAIL_V2_OUTBOX_POLL_INTERVAL_MS`, `APP_EMAIL_V2_OUTBOX_BATCH_SIZE`, `APP_VERIFICATION_OTP_HMAC_SECRET`, `APP_VERIFICATION_RATE_LIMIT_REGISTRATION_PER_MINUTE`, `APP_VERIFICATION_RATE_LIMIT_VERIFY_PER_MINUTE`, `APP_VERIFICATION_RATE_LIMIT_RESEND_PER_MINUTE`, `APP_VERIFICATION_RATE_LIMIT_MAX_BUCKETS`.

### Frontend

`VITE_API_BASE_URL`, `VITE_GOOGLE_MAPS_API_KEY`.

## Migration and deployment notes

- Flyway V8 (`V8__create_email_delivery_outbox.sql`) is additive and creates `email_delivery_outbox` with a unique token link, status/attempt constraints, and due/token indexes. Existing V2–V7 migrations and legacy tables are untouched.
- The outbox and new entity mapping require V8 before starting the updated backend with `DDL_AUTO=validate`.
- Deploying this version changes the registration success response from `201` with user data to `202` with generic `null` data, changes resend wording to conditional future delivery, and changes the HMAC key interpretation as noted above. Update clients and operational runbooks accordingly.
- Flyway V10 (`V10__add_v2_public_map_visibility.sql`) is additive to V2 `user_profiles`: it adds `map_visible` (default false), a backfilled unique opaque `public_id`, nullable public approximation coordinates/level/resolved-at fields, validation constraints, and partial indexes. It does not modify earlier migrations or legacy tables. Profiles stay hidden until the owner opts in and a valid canonical state/country approximation is persisted; deploy the backend with V10 applied before serving the updated profile/map code with `DDL_AUTO=validate`.
- `docker-compose.yml` remains local-development-only. Its known database defaults are accepted by the default configuration only for a parsed loopback JDBC URL; known defaults remain rejected for non-loopback database URLs.
