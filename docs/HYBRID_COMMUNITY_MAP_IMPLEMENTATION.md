# GEOSPATIALS Hybrid Community Map — As-Built Implementation Record

> **Current-status note:** This document is retained as the historical record
> for the legacy aggregate-only map implementation. The `/map` route now uses
> the V2 Google Maps public discovery experience documented in
> [V2_PUBLIC_MAP.md](./V2_PUBLIC_MAP.md); `VITE_MAP_STYLE_URL` and MapLibre
> references below are historical and not current frontend configuration.
> Legacy `/api/v1/map/**` aggregate endpoints remain in the backend for
> compatibility.

Status: **IMPLEMENTED IN THE WORKING TREE — NOT PRODUCTION-READY**
Date: 2026-12-16
Scope: country and state/UT aggregate distribution only.

This document records what was actually built, how it behaves, how it is tested,
and which approvals or environment checks remain outstanding. It supersedes the
stale "future implementation" statements in
[`HYBRID_COMMUNITY_MAP_ARCHITECTURE.md`](./HYBRID_COMMUNITY_MAP_ARCHITECTURE.md)
and records the implementation follow-up to
[`HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md`](./HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md).

No production readiness is claimed. Dataset licensing, each existing
environment's migration state, external provider configuration, and security,
privacy, legal, and operational approvals remain blockers (Section 16).

---

## 1. Implemented Scope

The map shows **privacy-safe aggregate bands** at:

- **Country** level.
- **State / Union Territory** level within a country.

Explicitly **not** implemented:

- City aggregates or city filters.
- Individual member markers.
- Member names, emails, phone numbers, internal owner UUIDs, or exact member
  coordinates.
- Public profile publication.
- Partner/organisation office publication.
- Individual discovery of any kind.

The initial geography is India-first (`IN`) but the schema and APIs are
country-agnostic. Any country and state/UT in the canonical tables can be served.

### 1.1 Delivered components

| Layer | Delivered |
|---|---|
| Schema | Flyway `V4` canonical geography, `V5` places + `member_geography`, `V6` registration/gallery tables |
| Geography | Canonical entities, repositories, normalizer, matching/review, import |
| Privacy | Threshold, bands, complementary suppression, residual differencing |
| Consent | Opt-in grant/revoke, one-time hashed links, email abstraction, audit, cache invalidation |
| Verification | Administrative location verification separate from consent |
| Public API | `GET /api/v1/map/aggregates`, `GET /api/v1/map/filter-options`, token confirmation |
| Admin API | Consent links, revoke, verification, match/review, GeoJSON import |
| Security | GET-only public map, session-based admin login + CSRF, origin guard, trusted-proxy-aware rate limit |
| Frontend | Live filters, MapLibre layers, popups, loading/empty/error/retry, abort |
| Tests | See Section 10 for results from the final post-change test run |

---

## 2. Canonical Geography Data Model

### 2.1 Identity rules

- Every canonical row has a **UUID primary key**.
- Human-readable rows also carry a **natural key**:
  - Country: ISO 3166-1 alpha-2 (`IN`).
  - State/UT: `(country_id, code)` (`IN` + `UP`).
  - Place: `(country_id, state_id, normalized_name)`.
- Public DTOs expose **natural keys only**, never internal UUIDs.
- Source provenance is stored in `geo_source_releases` and referenced by each
  canonical row and derived point.

### 2.2 V4 tables — `V4__create_canonical_geography.sql`

| Table | Purpose | Key constraints |
|---|---|---|
| `geo_source_releases` | Immutable source/version/checksum provenance | Unique `(provider, dataset, version, checksum_sha256)`; checksum must be 64 lowercase hex |
| `geo_countries` | Canonical country | Unique ISO alpha-2, unique normalized name, alpha-2 format check |
| `geo_states` | Canonical state/UT, one country | Unique `(country_id, code)`, unique `(country_id, normalized_name)` |
| `geo_country_points` | One derived representative point per country | Unique `country_id`; lat/lon range checks |
| `geo_state_points` | One derived representative point per state | Unique `state_id`; lat/lon range checks |

Point tables store `algorithm`, `crs`, `source_checksum`, `source_release_id`,
`library_version`, `derived_at`, and `containment_verified`.

### 2.3 V5 tables — `V5__create_places_and_member_geography.sql`

| Table | Purpose | Key constraints |
|---|---|---|
| `geo_places` | Optional canonical place identity | Unique `(country_id, state_id, normalized_name)` |
| `geo_place_external_ids` | Source-scoped external identifiers (e.g. GeoNames) | Unique `(provider, external_id, source_release_id)` |
| `geo_place_aliases` | Alternate names | Indexed normalized alias |
| `member_geography` | **Single authoritative member → canonical geography association** | Unique `(owner_type, owner_id)`; status/source/confidence checks |
| `geo_match_candidates` | Ambiguous/unmatched matches awaiting review | Owner/status/confidence checks |

`member_geography` allows `country_id` to be null so an `UNMATCHED` row can exist
without inventing a country. A `REJECTED` row must record `reviewed_by` and
`reviewed_at`.

### 2.4 Ownership of member geography

| Model | Role after implementation |
|---|---|
| `member_geography` | **Authoritative** canonical country/state/place FKs used for aggregation |
| `UserLocation` | Free-text labels, private/public coordinates, visibility; not canonical identity |
| `LocationVerification` | Administrative verification workflow; not canonical identity and never consent |

Aggregation reads only `member_geography` joined to `map_consents`. It never
reads the four registration tables directly.

### 2.5 Additivity and idempotency

- V4 and V5 use `CREATE TABLE IF NOT EXISTS` / `CREATE INDEX IF NOT EXISTS` and
  add no columns to existing tables.
- V2 and V3 are **byte-for-byte untouched**.
- `V1` remains absent; `baseline-on-migrate` still applies (see Section 16).

---

## 3. Matching, Review, and Import

### 3.1 Normalization

`GeographyNormalizer.normalize`:

- trims and lowercases;
- collapses whitespace;
- removes punctuation;
- strips diacritics (for example `São Paulo` → `sao paulo`);
- returns `null` for blank or punctuation-only input.

### 3.2 Matching rules

`GeographyMatchingService` normalizes free-text country/state/city and looks up
canonical rows. It records a `member_geography` row and/or a
`geo_match_candidates` row:

- Exact country + exact state + exact place → `MATCHED`, high confidence.
- Country + state only → `MATCHED` at state level with lower confidence.
- Country only → `MATCHED` at country level with lower confidence.
- A state supplied without a valid country, or multiple place matches →
  `AMBIGUOUS`/candidate, never auto-assigned.
- No country → `UNMATCHED`.

Matching:

- never rewrites registration free text;
- never infers or grants consent;
- never promotes a candidate automatically; an administrator must approve or
  reject it;
- excludes unmatched/ambiguous/rejected members from aggregates.

### 3.3 GeoJSON import and provenance

`GeoImportService.importGeoJson` accepts a GeoJSON `FeatureCollection` from an
admin multipart upload or an optional startup import. It:

1. Enforces the configured file-size and feature-count limits (defaults: 25 MiB
   and 10,000 features) and computes the uploaded bytes' SHA-256.
2. Requires an exact expected SHA-256 checksum.
3. Finds or creates an immutable `geo_source_releases` row with provider,
   dataset, version, license identifier, attribution, artifact URL, checksum,
   and notes. Required provenance must match an existing release to be treated
   as a duplicate.
4. For ADM0 features: upserts the country and derives its representative point.
5. For ADM1 features: requires `countryIso2`, requires the ADM0 country to exist,
   upserts the state, and derives its representative point.
6. Accepts Polygon/MultiPolygon geometries only; validates topology, WGS84
   coordinate system, and longitude/latitude bounds.
7. Stores geometry checksum, CRS, algorithm, library provenance, and containment
   status on the point.
8. Runs in a transaction: a later invalid feature rolls the entire import back.
   Validation errors returned publicly are generic.
9. Returns release ID, country count, state count, skipped count, and checksum.

The importer **does not download** artifacts. It does not use GeoNames
coordinates as centroids. No unapproved geography dataset has been imported;
real datasets remain blocked pending licensing approval (Section 16).

### 3.4 Representative-point algorithm

`RepresentativePointService`:

1. Parses GeoJSON with JTS.
2. Repairs invalid geometry with `GeometryFixer`.
3. Projects from EPSG:4326 into an equal-area CRS.
4. Selects the **largest polygon component**, so distant islands do not pull the
   point offshore.
5. Takes the JTS interior point (not a naive centroid), so the result is inside
   the polygon and outside holes.
6. Transforms the point back to EPSG:4326.
7. Verifies containment in the original WGS84 geometry; falls back to a safe
   interior point if the projected result is outside.
8. Stores `LARGEST_COMPONENT_INTERIOR_POINT_V1`, the CRS name, provenance, and
   `containmentVerified`.

CRS policy:

- Default calculation CRS: **EPSG:6933** (global equal-area).
- Benchmark/fallback: **India Albers Equal Area** with standard parallels
  12.5°N/26.5°N and central meridian 80°E.
- Final stored coordinates: **EPSG:4326**.
- JTS + PROJ4J are used; PostGIS is not required.

The benchmark test asserts that both CRSs produce contained points and that the
displacement for a compact polygon stays below 500 km. This is a sanity
benchmark, not a national boundary accuracy survey.

---

## 4. Consent Lifecycle

### 4.1 Defaults and independence

- `map_consents.aggregate_consent` defaults **false**.
- Existing members are **not** auto-opted-in.
- Consent is independent of location visibility.
- Location verification does **not** grant consent.
- A consent record does not imply a canonical geography match, and a match does
  not imply consent.

### 4.2 Grant flow

1. An authenticated administrator creates a one-time link for an existing owner:
   `POST /api/v1/admin/map/consent-links`.
2. The token is 32 secure random bytes, Base64 URL-encoded without padding
   (43 characters).
3. Only the **SHA-256 hash** is stored. With an enabled/configured email
   provider, the token is sent through the provider-neutral delivery interface
   and the API response does not contain it. When delivery is unconfigured,
   link creation fails rather than reporting success. An explicit
   non-production manual-delivery mode can return the token once; it is
   disabled by default and must not be enabled in production.
4. Creating a new link revokes any outstanding unused link for the same owner and
   action.
5. The member opens the link and submits the token plus
   `policyAccepted: true` to the public confirmation endpoint.
6. The server hashes the token, requires it to be unused, unrevoked, unexpired,
   and bound to an existing owner, then records the grant.
7. The token is marked used. Grant/revoke writes an audit row with previous/new
   value, actor type, actor identifier, policy version, correlation ID, and
   timestamp.
8. The aggregate cache is invalidated immediately.

Validation:

- Link expiry defaults to 30 minutes; allowed `5–30` minutes.
- Token scope is `AGGREGATE`.
- Unknown, expired, used, revoked, or orphaned tokens return **410 Gone**.
- `policyAccepted: false` is rejected with **400**.
- Raw tokens are never stored in plaintext, logged, or written to audit rows.

### 4.3 Revocation flow

1. A member confirms a `REVOKE_AGGREGATE` link, or an administrator calls
   `POST /api/v1/admin/map/consents/{ownerType}/{ownerId}/revoke`.
2. The active consent row is marked revoked with `aggregate_consent_revoked_at`.
3. Outstanding unused links are revoked.
4. An audit row records `REVOKE`.
5. The aggregate cache is invalidated immediately.
6. The next public query re-reads database eligibility, so the member disappears
   from the aggregate even if a cache entry somehow survived.

Revoking a member who already has no active consent is a no-op: no audit row and
no cache invalidation.

### 4.4 Verification is separate

`PATCH /api/v1/admin/map/locations/{ownerType}/{ownerId}/verification` records an
administrative verification status and optional canonical references. The
response includes `aggregateConsentGranted` read from the consent table; the
verification operation never changes it.

---

## 5. Privacy-Safe Aggregation

`AggregatePrivacyService` converts exact eligible counts into bands. All
filtering happens **before** thresholding.

### 5.1 Threshold and bands

- Minimum cohort: **5**.
- Bands: `5-9`, `10-24`, `25-49`, `50-99`, `100+`.
- A bucket below 5 is suppressed and counted in `suppression.belowThreshold`.
- Suppressed state buckets are **not** rolled into the country total.

### 5.2 Eligible population

The native query aggregates only rows where:

- `member_geography.match_status = 'MATCHED'`; and
- the matching `map_consents` row has `aggregate_consent = TRUE`.

Unmatched, ambiguous, rejected, and non-consenting members are excluded.

### 5.3 Complementary suppression

For a bucket:

- If the bucket total is below 10, no role breakdown is shown, because a role
  count and its complement cannot both reach 5.
- A role category is shown only when the role count **and** its complement are
  both at least 5.
- A role filter (`role=LEARNER`, etc.) is returned only when the requested role
  count and the complement are both at least 5.

### 5.4 Residual differencing protection

At country level:

- Country total is the sum of its state rows plus any rows with no state.
- If the members without a state form a residual of 1–4, the country total is
  suppressed.
- If subtracting the released state totals leaves a hidden residual of 1–4, the
  country total is suppressed. Otherwise a released state could be subtracted
  from the country total to recover a small hidden group.

At state level:

- A state below 5 is suppressed, not merged upward.
- The response never includes the exact hidden count.

### 5.5 Snapshot, cache, and rate limiting

- Every response carries a random `snapshotId` and `snapshotAt`.
- The cache stores only **already-suppressed** response DTOs, keyed by normalized
  filters and a generation counter.
- TTL defaults to 60 seconds (`MAP_CACHE_TTL_SECONDS`).
- Any consent or geography mutation increments the generation and clears the
  cache.
- Public aggregate/filter-option GETs are rate-limited per client:
  - 60 requests/minute and 600/hour by default.
  - `429` with `Retry-After` when exceeded.
  - The limiter is in-memory and per instance; a shared store is required for
    multi-instance deployments.

### 5.6 Representative-point failure behavior

If a bucket has no canonical representative point, the group is omitted rather
than assigned an invented coordinate. If a state point is missing but the country
point exists, the country point is used with the state label.

### 5.7 Privacy limits

Thresholding, banding, complementary suppression, and residual differencing raise
the cost of re-identification but are **not** a formal privacy guarantee. The
implementation does **not** provide differential privacy, query auditing, or
protection against an attacker with strong side information and repeated adaptive
queries. These remain launch risks (Section 16).

---

## 6. Public API Contracts

All public map reads are `GET` only. Any other method on `/api/v1/map/**`
returns an authentication error (401 for anonymous requests) and is never public.

### 6.1 `GET /api/v1/map/aggregates`

Query parameters (all optional):

| Parameter | Values | Notes |
|---|---|---|
| `country` | ISO alpha-2, e.g. `IN` | Case-insensitive |
| `state` | State/UT code, e.g. `UP` | Requires/uses the selected country |
| `role` | `LEARNER`, `EXPERT`, `PARTNER`, `ORGANISATION` | Case-insensitive |
| `level` | `COUNTRY`, `STATE` | Defaults to `STATE` when `country` is supplied, otherwise `COUNTRY` |

Example:

```http
GET /api/v1/map/aggregates?country=IN&state=UP&role=LEARNER&level=STATE
```

```json
{
  "snapshotId": "8f6d0f1e-6a34-4a4e-9d7c-0f0f0f0f0f0f",
  "snapshotAt": "2026-12-16T03:30:00Z",
  "level": "STATE",
  "filters": {
    "country": "IN",
    "state": "UP",
    "role": "LEARNER"
  },
  "groups": [
    {
      "country": { "id": "IN", "name": "India" },
      "state": { "id": "UP", "name": "Uttar Pradesh" },
      "latitude": 26.84,
      "longitude": 80.94,
      "countBand": "5-9",
      "categories": [
        { "role": "LEARNER", "countBand": "5-9" }
      ]
    }
  ],
  "suppression": {
    "belowThreshold": 0,
    "fallbackApplied": false
  }
}
```

Guarantees:

- No member IDs, owner UUIDs, emails, phone numbers, or member coordinates.
- `id` fields are natural keys.
- `latitude`/`longitude` are canonical representative points.
- Exact counts are never returned.

### 6.2 `GET /api/v1/map/filter-options`

```http
GET /api/v1/map/filter-options?country=IN
```

```json
{
  "snapshotId": "…",
  "snapshotAt": "2026-12-16T03:30:00Z",
  "countries": [{ "id": "IN", "name": "India" }],
  "states": [
    { "id": "MH", "name": "Maharashtra" },
    { "id": "UP", "name": "Uttar Pradesh" }
  ]
}
```

States are returned only when `country` is supplied and resolves to a canonical
country.

### 6.3 `POST /api/v1/map/consent-links/confirm`

```json
{ "token": "raw-token-returned-once", "policyAccepted": true }
```

```json
{
  "scope": "AGGREGATE",
  "action": "GRANT_AGGREGATE",
  "consent": true,
  "confirmedAt": "2026-12-16T03:31:00Z"
}
```

Status codes:

| Status | Meaning |
|---|---|
| `200` | Consent recorded |
| `400` | Missing token or policy not accepted |
| `410` | Unknown, expired, used, revoked, or orphaned token |

### 6.4 Error shape

Errors use the existing `ApiError` shape:

```json
{
  "timestamp": "2026-12-16T03:31:00Z",
  "status": 410,
  "error": "Gone",
  "message": "This consent link is no longer valid.",
  "path": "/api/v1/map/consent-links/confirm",
  "fieldErrors": {}
}
```

---

## 7. Admin API Contracts

Map admin routes are under `/api/v1/admin/map/**` and require `ROLE_ADMIN`.
Browser clients use a cookie-backed session and must bootstrap/send CSRF tokens
for every unsafe request. HTTP Basic remains available for intended machine
clients, but does not bypass CSRF. Supplied Origin/Referer values are checked
against exact configured browser origins as defense-in-depth.

Browser session endpoints:

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/session/csrf` | Create/return a no-store CSRF token before login |
| `POST` | `/api/v1/admin/session/login` | Authenticate, rotate session ID and CSRF token |
| `POST` | `/api/v1/admin/session/logout` | Require CSRF and invalidate the session |

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/consent-links` | Create a one-time grant/revoke link | `202`; token not returned in email mode; manual mode is default-off |
| `POST` | `/consents/{ownerType}/{ownerId}/revoke` | Revoke aggregate consent | `200` |
| `PATCH` | `/locations/{ownerType}/{ownerId}/verification` | Record location verification | `200` |
| `POST` | `/matches/{ownerType}/{ownerId}` | Match a registration's country/state/city | `204` |
| `GET` | `/matches/pending` | List pending match candidates | `200` |
| `POST` | `/matches/candidates/{candidateId}/review` | Approve/reject a candidate | `204` |
| `POST` | `/geography/import` | Multipart GeoJSON import | `200` |

### 7.1 Consent-link request

```json
{
  "ownerType": "LEARNER",
  "ownerId": "00000000-0000-0000-0000-000000000000",
  "action": "GRANT_AGGREGATE",
  "policyVersion": "2026-05",
  "expiresInMinutes": 15
}
```

The request is rejected with `400` when the owner does not exist, the action is
unsupported, or the expiry is outside 5–30 minutes. Expiry defaults to 30
minutes. With no configured delivery mode the response is `503` and no token is
returned; successful email mode also omits the token from the response.

### 7.2 Match review

```json
{ "approve": true, "reviewer": "admin" }
```

Approval promotes the pending candidate to a matched `member_geography`
association and records the reviewer/timestamp. Rejection requires reviewer
metadata and never creates an eligible association.

### 7.3 GeoJSON import

Multipart fields:

- required: `provider`, `dataset`, `version`, `licenseId`, `attribution`,
  `checksumSha256`, `file`.
- optional: `releaseDate`, `licenseUrl`, `artifactUrl`, `countryIso2`, `notes`.

An ADM0 import can create the country. An ADM1 import requires `countryIso2` and
an already-imported country.

---

## 8. Frontend Integration

`frontend/src/pages/MapPage.jsx` is lazy-loaded by the router (`/map`).

Behavior:

- Creates a MapLibre map with navigation and scale controls.
- Uses `VITE_MAP_STYLE_URL` or the OpenFreeMap Liberty style by default.
- Fetches filter options on mount and when the country changes.
- Fetches aggregates on mount and whenever country/state/role changes.
- Aborts the previous request when filters change, so stale responses never
  render.
- Renders a GeoJSON source with circle and label layers.
- Opens a popup showing the band, state/country label, role bands, and the note
  “Aggregated band. Individual members are never shown.”
- Shows distinct loading, empty, error, and retry states.
- Cleans up the map, resize observer, window listener, and animation frames on
  unmount.
- Treats filter-option failure as non-fatal; aggregates still render with an
  empty selector.

`frontend/src/services/mapService.js`:

- Sends only `country`, `state`, `role`, and `level`.
- Maps `429` to a rate-limit message.
- Maps network failures to a friendly message.
- Re-throws `AbortError` unchanged.
- Uses `VITE_API_BASE_URL` (default `http://localhost:8080`).

Navigation:

- `frontend/src/components/ui/CurvedMenu.jsx` lists **Map** after **Gallery**.
- Vercel rewrites `/map`, `/gallery*`, and `/admin/upload` to `index.html`.
- The frontend Dockerfile exposes `VITE_MAP_STYLE_URL` at build time.

Build note: MapLibre is isolated in a lazy map-route chunk (~1.1 MB raw,
~305 kB gzip). Vite warns that the chunk exceeds 500 kB. This does not affect the
home page bundle, but further code-splitting or a lighter style is an
optimization, not a correctness issue.

---

## 9. Security Model

| Control | Implemented | Notes |
|---|---|---|
| Public map reads | GET only | Other methods on `/api/v1/map/**` are denied |
| Public consent confirmation | POST + one-time hashed token | 410 for invalid tokens |
| Admin authentication | Session login for browser; HTTP Basic retained for read-only machine clients | In-memory admin; password ≥16 chars |
| Admin authorization | `ROLE_ADMIN` on `/api/v1/admin/**` | |
| Session fixation | Enabled | Session ID changes on successful login |
| CSRF | Enabled for unsafe `/api/v1/admin/**` requests | Login/logout and writes require a valid session CSRF token |
| Cross-origin admin writes | `AdminWriteOriginFilter` | Checks supplied Origin/Referer against exact configured origins as defense-in-depth |
| Session cookies | Configurable | Secure, HttpOnly, SameSite, timeout and cookie name |
| Rate limiting | In-memory per client | Aggregate/filter-options only; returns `429` with `Retry-After`; exact trusted proxy allowlist; single-instance only |
| Token storage | SHA-256 hash only | No token in email-mode response or logs; manual token delivery disabled by default |
| PII in public DTOs | None | No owner IDs, contacts, or member coordinates |
| Actuator | `/actuator/health` public | Details hidden |

Browser admin flow bootstraps CSRF at
`GET /api/v1/admin/session/csrf`, logs in at
`POST /api/v1/admin/session/login`, includes session cookies and the rotated
CSRF token on unsafe admin requests, then invalidates the session at
`POST /api/v1/admin/session/logout`. Credentialed CORS must list exact browser
origins. `server.forward-headers-strategy=none` preserves the socket peer;
`X-Forwarded-For` is used only when that peer matches an exact configured
`MAP_TRUSTED_PROXIES` IP/CIDR. Default proxy allowlist is empty. In-memory
cache/rate limits are single-instance only.

---

## 10. Migrations and Test Evidence

> Test results in this section are a recorded baseline from 2026-12-16, not a
> guarantee for a later checkout or environment. Re-run the commands in Section
> 14 before release.

### 10.1 Migrations

| Migration | State |
|---|---|
| `V1` | Absent from the current migration directory |
| `V2__create_user_locations.sql` | Not modified in this worktree; SHA-256 `db0a47b590f4374c1cdbf4876c1b38f25597d5f91e7382187e010c6d6b090944` |
| `V3__create_phase1_map_consent_domain.sql` | Not modified in this worktree; SHA-256 `f072a8a27aef8ef7ff7cc26c5e43088a61f6818038262ad95ac07a59523318b1` |
| `V4__create_canonical_geography.sql` | Additive and idempotent |
| `V5__create_places_and_member_geography.sql` | Additive and idempotent |
| `V6__create_registration_and_gallery_tables.sql` | Additive and idempotent; completes fresh-install JPA schema |

V2/V3 are untracked at the inspected Git baseline, so the current hashes cannot
be compared with a committed baseline; the hashes above identify the inspected
files only. V1/V2/V3 were not edited. Migration tests run against disposable
PostgreSQL containers only. No production or staging database was contacted.

### 10.2 Backend tests

Command:

```bash
cd backend
mvn -B -q test
```

Result:

```
131 tests, 0 failures, 0 errors, 0 skipped (25 test suites)
```

Included suites:

| Suite | Tests | Coverage |
|---|---|---|
| `MapAggregateIntegrationTest` | 19 | Public aggregate privacy, filter behavior, registration/gallery compatibility, fresh schema validation, admin login, CSRF, logout, and no consent from verification/matching |
| `CanonicalGeographyMigrationTest` | 1 | Fresh V2–V6 schema and constraints |
| `MapConsentPostgresMigrationTest` | 1 | Existing V3 consent schema on PostgreSQL |
| `AggregatePrivacyServiceTest` | 14 | Thresholds, band boundaries, complementary suppression, residual differencing |
| `ConsentLinkServiceTest` | 8 | Hashed one-time tokens, scope, expiry, email/manual delivery behavior |
| `RepresentativePointServiceTest` | 5 | Containment, CRS benchmark, multipart, holes, invalid input |
| `MapConsentServiceTest` | 5 | Grant/revoke audit, idempotency, automatic cache invalidation |
| `AdminWriteOriginFilterTest` | 8 | Cross-origin rejection, allowed origin, reads, non-admin |
| `MapRateLimitFilterTest` | 5 | Per-minute 429, `Retry-After`, independent clients, bypass |
| Other unit/integration suites | 65 | V3-to-V6 upgrade preservation, GeoJSON transaction rollback, exception/log redaction, trusted proxy, delivery, registration/gallery and entity regressions |

Testcontainers was pinned to **1.21.4** because 1.21.3 fails Docker Engine 29
API negotiation with `BadRequestException Status 400`.

### 10.3 Frontend tests

Command:

```bash
cd frontend
npm test
```

Result:

```
4 test files passed, 21 tests passed
```

Coverage:

- Existing map service, map page, and routing suites plus `AdminUploadPage.test`
  (2 tests) for CSRF-before-login, session cookies, unsafe-request token,
  logout, and public GET behavior.

### 10.4 Frontend build

Command:

```bash
cd frontend
npm run build
```

Result: success (Vite 8.3.4, 43 modules). The map route is emitted as a separate
lazy chunk. The minified map chunk is 1,104.38 kB and Vite reports its
>500 kB advisory; build exit status is successful.

---

## 11. Local Development Setup

Prerequisites:

- Java 21 and Maven 3.9+.
- Node.js 22+ and npm.
- Docker (for Testcontainers tests) or a disposable PostgreSQL instance.
- PostgreSQL 15+ for manual runs.

### 11.1 Backend

```bash
cd backend
# Export DB_URL, DB_USERNAME, DB_PASSWORD, ADMIN_USERNAME, and ADMIN_PASSWORD
# using values for your local PostgreSQL instance and administrator account.
# Never commit these values. If using the Compose service, set them to match
# the local-only database configuration in docker-compose.yml.
mvn spring-boot:run
```

Flyway applies V2–V6 to an empty database. The default profile uses
`DDL_AUTO=validate` and `FLYWAY_BASELINE_ON_MIGRATE=false`. The `dev` profile
may use `update` for local development only; never use that setting for a
deployed database.

Fresh install: use an empty disposable PostgreSQL database and let V2–V6 run.
Existing install: inspect Flyway history and schema read-only, rehearse on a
disposable sanitized copy, and verify V3 data preservation before rollout.
Unknown non-empty schemas are not silently baselined: baseline-on-migrate is
false by default. See [Section 13 Deployment Notes](#13-deployment-notes) for
deployment safeguards and the [Configuration Guide](./CONFIGURATION.md) for the
environment split. There is no standalone `DEPLOYMENT_GUIDE.md` in this
repository. Hibernate `validate` requires all tables/columns represented by
V2–V6, including registration and gallery tables created by V6.

### 11.2 Synthetic demo data

Never enable in production:

```bash
export MAP_DEMO_DATA_ENABLED=true
```

This seeds synthetic canonical states and consenting members. It is idempotent
and does not create registration rows.

### 11.3 Frontend

```bash
cd frontend
# Optional: copy frontend/.env.example to frontend/.env (gitignored) to set
# VITE_API_BASE_URL and VITE_MAP_STYLE_URL. The local defaults work without it.
npm ci
npm run dev
```

Open `http://localhost:5173/map`.

### 11.4 Health check

```bash
curl -s http://localhost:8080/actuator/health
```

Expected: `{"status":"UP"}`.

---

## 12. Environment Variables

### 12.1 Backend

| Variable | Default / notes | Purpose |
|---|---|---|
| `DB_URL` | Set per environment (see `application.yml`) | Database URL; local fallback is development-only |
| `DB_USERNAME` | Set per environment (see `application.yml`) | Database user; local fallback is development-only |
| `DB_PASSWORD` | Secret; set per environment | Database password; never reuse a development fallback |
| `PORT` | `8080` | HTTP port |
| `DDL_AUTO` | `validate` | Hibernate schema validation; requires the complete V2–V6 schema |
| `FLYWAY_ENABLED` | `true` | Flyway on/off |
| `FLYWAY_BASELINE_ON_MIGRATE` | `false` | Prevents silently baselining unknown non-empty schemas; enable only after rehearsal |
| `FLYWAY_BASELINE_VERSION` | `1` | Baseline version |
| `FLYWAY_VALIDATE_ON_MIGRATE` | `true` | Validate checksums |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:5174` | Browser origins allowed to call `/api/**` |
| `STORAGE_LOCATION` | `/app/uploads` | Gallery/document upload root |
| `ADMIN_USERNAME` | Set per environment (see `application.yml`) | In-memory administrator account; local fallback is development-only |
| `ADMIN_PASSWORD` | Secret; set per environment | Must be ≥16 chars; use a unique secret; never reuse a development fallback |
| `SESSION_TIMEOUT` | `30m` | Browser administrator session lifetime |
| `SESSION_COOKIE_NAME` | `GEOSPATIALS_SESSION` | Session cookie name |
| `SESSION_COOKIE_SECURE` | `false` | Set `true` for HTTPS |
| `SESSION_COOKIE_HTTP_ONLY` | `true` | Keep `true` |
| `SESSION_COOKIE_SAME_SITE` | `lax` | Use `none` only for cross-site HTTPS browser deployment |
| `MAP_CACHE_TTL_SECONDS` | `60` | Suppressed-DTO cache TTL |
| `MAP_RATE_LIMIT_PER_MINUTE` | `60` | Public map requests/minute/client |
| `MAP_RATE_LIMIT_PER_HOUR` | `600` | Public map requests/hour/client |
| `MAP_TRUSTED_PROXIES` | empty | Exact proxy IP literals/CIDRs allowed to supply `X-Forwarded-For` |
| `MAP_DEMO_DATA_ENABLED` | `false` | Synthetic demo data; never production |
| `GEO_IMPORT_ENABLED` | `false` | Startup GeoJSON import |
| `GEO_IMPORT_MAX_FILE_BYTES` | `26214400` | GeoJSON byte limit (25 MiB) |
| `GEO_IMPORT_MAX_FEATURES` | `10000` | Feature limit |
| `GEO_IMPORT_FILE` | empty | Local import file path |
| `GEO_IMPORT_PROVIDER` | `geoBoundaries` | Import provider |
| `GEO_IMPORT_DATASET` | `IND-ADM1` | Import dataset |
| `GEO_IMPORT_VERSION` | `unknown` | Import version |
| `GEO_IMPORT_COUNTRY_ISO2` | `IN` | Country for ADM1 import |
| `GEO_IMPORT_CHECKSUM` | empty | Expected SHA-256 |
| `GEO_IMPORT_LICENSE_ID` | empty | License identifier |
| `GEO_IMPORT_LICENSE_URL` | empty | License URL |
| `GEO_IMPORT_ATTRIBUTION` | empty | Attribution text |
| `GEO_IMPORT_ARTIFACT_URL` | empty | Source artifact URL |
| `CONSENT_EMAIL_ENABLED` | `false` | Enable only with a configured, approved sender |
| `CONSENT_ALLOW_MANUAL_DELIVERY` | `false` | Non-production only; controls one-time raw token response |
| `CONSENT_PUBLIC_BASE_URL` | empty | Public origin used to construct email consent link |
| `CONSENT_EMAIL_FROM` | empty | Approved sender address |
| `CONSENT_EMAIL_SUBJECT` | application default | Consent email subject |
| `SPRING_MAIL_HOST` | empty | SMTP provider host |
| `SPRING_MAIL_PORT` | `587` | SMTP provider port |
| `SPRING_MAIL_USERNAME` | Set per environment | Provider-issued SMTP username |
| `SPRING_MAIL_PASSWORD` | Secret; set per environment | Provider-issued SMTP password; store as a secret |

`application.yml` contains local-development fallback values for datasource and
administrator settings. They are intentionally not reproduced in this document
and must be overridden for any shared or deployed instance; see the
[Configuration Guide](./CONFIGURATION.md).

### 12.2 Frontend

| Variable | Default | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080` | Backend base URL |
| `VITE_MAP_STYLE_URL` | `https://tiles.openfreemap.org/styles/liberty` | MapLibre style URL |

The browser admin UI obtains a CSRF token before login, retains the session
cookie and rotated CSRF token in memory, sends both with unsafe requests, and
invalidates the session on logout. Credentialed CORS must use exact allowed
origins and a compatible cookie SameSite/Secure configuration. Public map GETs
do not require admin authentication.

---

## 13. Deployment Notes

### 13.1 Backend

- Build the image from `backend/Dockerfile`.
- Run a single instance until the in-memory cache/rate limiter is replaced with a
  shared store.
- Create and mount a persistent uploads volume at `/app/uploads`.
- Provide database and admin secrets through the platform secret manager, never
  Git.
- Set exact browser `CORS_ALLOWED_ORIGINS`; configure Secure/HttpOnly/SameSite
  session cookies for the actual HTTPS topology.
- Set `MAP_TRUSTED_PROXIES` to only the reverse proxy's exact IP/CIDR entries
  and ensure the proxy overwrites forwarded headers.
- Keep `MAP_DEMO_DATA_ENABLED=false` and `GEO_IMPORT_ENABLED=false` unless an
  approved import is being performed.
- Keep consent email disabled until an approved provider's SMTP variables are
  configured. Keep manual token delivery disabled.
- Health check: `GET /actuator/health`.

### 13.2 Frontend

- Build with `VITE_API_BASE_URL` and `VITE_MAP_STYLE_URL` build arguments.
- Serve through Nginx (`frontend/nginx.conf`) or Vercel.
- Vercel rewrites already cover `/map`, `/gallery*`, and `/admin/upload`.
- The map style host must be reachable from the browser; a blocked style URL
  produces the map error state.

### 13.3 Rollback

- Flyway migrations are forward-only. Do not delete history rows to retry.
- V4/V5/V6 are additive; application rollback does not require dropping them.
- Restore from a verified backup before attempting any destructive repair.
- A failed migration should stop the deployment, not be auto-repaired.

---

## 14. Verification Commands

```bash
# Backend: unit + migration + integration
cd backend && mvn -B -q test

# Explicit disposable-PostgreSQL V3-to-V6 upgrade test
cd backend && mvn -B -q -Dtest=MapConsentUpgradeMigrationTest test

# Explicit fresh-install and Hibernate validate integration test
cd backend && mvn -B -q -Dtest=MapAggregateIntegrationTest test

# Frontend: unit/component tests
cd frontend && npm test

# Frontend: production build
cd frontend && npm run build

# Backend: package
cd backend && mvn -B -DskipTests package
```

---

## 15. File Inventory (map work)

Backend — schema:

- `backend/src/main/resources/db/migration/V4__create_canonical_geography.sql`
- `backend/src/main/resources/db/migration/V5__create_places_and_member_geography.sql`
- `backend/src/main/resources/db/migration/V6__create_registration_and_gallery_tables.sql`

Backend — entities/enums/repositories:

- `entity/GeoSourceRelease.java`, `GeoCountry.java`, `GeoState.java`,
  `GeoCountryPoint.java`, `GeoStatePoint.java`, `GeoPlace.java`,
  `GeoPlaceExternalId.java`, `GeoPlaceAlias.java`, `MemberGeography.java`,
  `GeoMatchCandidate.java`
- `enums/GeographyMatchStatus.java`, `GeographyMatchSource.java`
- `repository/Geo*Repository.java`, `MemberGeographyRepository.java`
- `repository/AggregateCountRow.java`

Backend — services:

- `AggregatePrivacyService.java`, `AggregateCacheService.java`,
  `AggregateMapService.java`
- `MapConsentService.java`, `ConsentLinkService.java`,
  `LocationVerificationService.java`
- `GeographyNormalizer.java`, `GeographyMatchingService.java`
- `RepresentativePointService.java`, `GeoImportService.java`

Backend — web/security/config:

- `controller/PublicMapController.java`, `AdminMapController.java`,
  `AdminSessionController.java`
- `config/SecurityConfig.java`, `CorsConfig.java`,
  `AdminWriteOriginFilter.java`, `ApiRequestLoggingFilter.java`,
  `ClientIpResolver.java`, `MapRateLimitFilter.java`, `MapDemoDataSeeder.java`,
  `GeoImportRunner.java`
- `dto/Map*.java`, `dto/Consent*.java`, `dto/Geography*.java`,
  `dto/LocationVerification*.java`, `dto/MatchCandidate*.java`

Backend — tests:

- `migration/CanonicalGeographyMigrationTest.java`
- `migration/MapConsentUpgradeMigrationTest.java`
- `service/MapAggregateIntegrationTest.java`
- `service/GeoImportTransactionIntegrationTest.java`
- `service/AggregatePrivacyServiceTest.java`
- `service/ConsentLinkServiceTest.java`
- `service/ConsentLinkDeliveryServiceTest.java`
- `service/MapConsentServiceTest.java`
- `service/RepresentativePointServiceTest.java`
- `service/GeographyNormalizerTest.java`
- `config/AdminWriteOriginFilterTest.java`, `config/ApiRequestLoggingFilterTest.java`,
  `config/ClientIpResolverTest.java`, `config/MapRateLimitFilterTest.java`
- `exception/GlobalExceptionHandlerTest.java`

Frontend:

- `src/pages/MapPage.jsx`, `src/pages/MapPage.test.jsx`
- `src/pages/AdminUploadPage.jsx`, `src/pages/AdminUploadPage.test.jsx`
- `src/services/mapService.js`, `src/services/mapService.test.js`
- `src/lib/router.jsx`, `src/lib/router.test.jsx`
- `src/map.css` (popup/retry/state styles)
- `vite.config.js`, `src/test/setup.js`
- `vercel.json`, `Dockerfile`

Documentation:

- `docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md` (this file)
- `docs/HYBRID_COMMUNITY_MAP_ARCHITECTURE.md` (historical spec + status banner)
- `docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md` (historical decisions + banner)

---

## 16. Known Limitations and Blockers

### 16.1 Blockers (require owner/legal/operations action)

| ID | Blocker | Impact |
|---|---|---|
| B1 | **Dataset licensing and provenance approval** | No real geography dataset is approved or included. Do not import any artifact until its license, attribution, and checksum are reviewed. |
| B2 | **Existing database schema state** | No production/staging database was accessed. Each owner must inventory and rehearse its own database state using an approved sanitized copy. |
| B3 | **Provider configuration** | Email sending is implemented behind a provider-neutral interface but disabled by default; SMTP credentials and approved sender/base URL must be supplied by the operator. |
| B4 | **Deployment security configuration** | Set exact CORS origins, HTTPS cookie flags, and trusted proxy IP/CIDRs. These values depend on the actual deployment and must not be guessed. |
| B5 | **Operational and review approvals** | No production deployment, penetration test, load test, legal review, accessibility review, or privacy sign-off has been completed. |
| B6 | **Multi-instance readiness** | In-memory cache and rate limiting are process-local. A shared implementation is required before running multiple backend instances. |

### 16.2 Technical limitations

- City-level aggregates are intentionally absent.
- Thresholding, banding, complementary suppression, and residual query blocking
  reduce disclosure risk, but do not constitute formal anonymity; no
  differential privacy is implemented or claimed.
- The cache and rate limiter are in-memory and per instance.
- Forwarded client addresses are used only when the immediate socket peer is in
  the configured exact trusted-proxy IP/CIDR list. The default list is empty.
- MapLibre is a large lazy chunk (>500 kB).
- `GeoImportService` supports GeoJSON only; no shapefile/zip ingestion.
- State/UT boundary changes require a new source release and re-import.
- Representative points are only as accurate as the supplied boundaries.
- The frontend defaults to a third-party style host; an air-gapped deployment
  must provide its own style.
- No automated accessibility or cross-browser E2E suite exists.
- Administrator accounts are in-memory; there is no user-management interface.
- `V1` is absent, and the V2/V3 files are untracked at the inspected Git
  baseline, so their current hashes could not be compared to committed
  historical checksums.

### 16.3 Outstanding validation

- Rehearse V4–V6 on an operator-approved sanitized copy of every existing
  environment's schema, including V3 data and any non-Flyway-managed tables.
- Verify the checksum/provenance of each separately approved geography artifact
  before import; none was imported in this work.
- Measure EPSG:6933 vs India Albers displacement across all India ADM1 units, not
  only the synthetic benchmark.
- Run security, privacy, accessibility, backup/restore, and load tests against
  the intended deployment topology.
- Supply and verify real SMTP configuration if email delivery is required.
- Verify TLS, browser credentials/CORS, session-cookie settings, and proxy
  address allowlisting with the actual reverse proxy.
- Replace the in-memory cache/limiter before scaling horizontally.

**Production readiness is not claimed.** Tests cover implemented behavior in
local/disposable environments only. Licensing, deployment-specific settings,
real database state, and independent operational/legal/security review remain
unverified.

---

## 17. Change Log

- Added canonical geography migrations V4/V5 and registration/gallery migration V6.
- Added canonical entities, repositories, matching, review, import, and
  representative-point derivation.
- Added consent grant/revoke, hashed one-time links, audit, and cache
  invalidation.
- Added privacy-safe country/state aggregation with bands, complementary
  suppression, residual differencing, snapshot, cache, and rate limiting.
- Added public and admin map controllers and security matchers.
- Added session-backed browser admin login, CSRF, logout, trusted proxy checks,
  generic public errors, and sensitive-log redaction.
- Added provider-neutral consent email delivery with default-off delivery and
  manual-token modes, plus strict GeoJSON provenance and rollback validation.
- Added frontend live data integration, filters, map layers, popups, states, and
  cleanup.
- Added backend unit/migration/integration and frontend component tests.
- Added this as-built record and status banners to historical docs.
