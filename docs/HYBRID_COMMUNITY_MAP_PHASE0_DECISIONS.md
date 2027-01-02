# GEOSPATIALS Hybrid Community Map — Phase 0 Decision Report

> **Superseding note (2027-01-02):** The `/map` route now uses the V2 Google
> Maps public discovery experience documented in
> [V2_PUBLIC_MAP.md](./V2_PUBLIC_MAP.md). MapLibre, `VITE_MAP_STYLE_URL`, and
> the aggregate-only `/map` UI described below are historical; legacy
> `/api/v1/map/**` aggregate endpoints remain for compatibility.

> **Implementation update (2026-12-16):** This report is retained as the
> historical Phase 0 decision record. It described the repository before
> implementation. The country/state-only scope, canonical geography, consent
> workflow, privacy-safe aggregate API, and frontend integration have since been
> implemented in the working tree. See
> [HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md](./HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md)
> for the as-built record, test evidence, and remaining blockers. The status
> statements below describe the Phase 0 point in time, not current status.

Status (historical): **PHASE 0 DECISION REPORT — NO IMPLEMENTATION AUTHORIZED AT THAT TIME**
Date: 2026-12-16
Scope: documentation and architecture decisions only.

This report records the Phase 0 architecture finalization for the GeoSpatials
Hybrid Community Map. It does not implement the geography foundation, backend
APIs, frontend integration, database migrations, or any other functionality.

No decision in this report is marked `APPROVED`. The project owner has not
explicitly approved any decision at the time of writing. Every major decision is
`PROPOSED` (recommended, awaiting approval) or `BLOCKED` (cannot be resolved from
repository evidence alone).

---

## 1. Executive Summary

The repository already contains a substantial amount of Hybrid Community Map
work in the working tree: map consent entities, consent-link tokens, location
verification, Flyway V2/V3 migrations, a MapLibre-based `/map` page, and a
stubbed map service. None of it is production-complete, and several pieces
conflict with each other or with the planning documentation.

Phase 0 resolves the *architecture direction* and separates it from
*implementation*. The main findings are:

1. **Scope is unresolved.** `docs/HYBRID_COMMUNITY_MAP_ARCHITECTURE.md` describes
   country, state, **and city** aggregates. The Phase 0 brief and the
   recommendation here are **country + state/UT only** at launch. This must be
   decided by the owner before Phase 2.
2. **Canonical geography does not exist yet.** There are no canonical country,
   state, or place tables. `LocationVerification` stores canonical IDs as free
   `VARCHAR` strings with no foreign keys.
3. **Member geography has competing owners.** `UserLocation` (free text +
   coordinates) and `LocationVerification` (canonical strings + admin status)
   both look like location sources of truth. A single authoritative association
   is recommended.
4. **Flyway is the critical blocker.** There is no real V1 initial-schema
   migration. V2 and V3 are untracked, unconfirmed in any environment, and V3 is
   not idempotent. `baseline-on-migrate=true` plus `ddl-auto=update` means
   Flyway is not the schema authority. A safe adoption strategy is required
   before any new migration.
5. **The map already exists in the working tree** (MapLibre, `/map` route,
   `MapPage.jsx`), which contradicts older documentation claims that no map
   exists. The service is a deliberate stub that throws
   `MapDataUnavailableError`; there is no live data path.
6. **Privacy and security need hardening before launch.** CSRF is globally
   disabled, admin auth is stateless HTTP Basic, and CORS does not allow
   `PATCH`/`PUT`, which the planned admin verification endpoint needs.
7. **Licensing is not approved.** geoBoundaries (CC BY 2.5 India candidate) and
   GeoNames (CC BY 4.0) require legal/commercial-use confirmation before import.

**Bottom line:** Phase 0 is complete as a decision report. Phase 1 cannot start
until the owner resolves the city-scope question and a read-only environment
inventory establishes the real database/Flyway state.

---

## 2. Existing Implementation Baseline

All statements below were verified against the working tree at the time of this
report. They are **not** claims about any deployed environment.

### 2.1 Toolchain and runtime (from `pom.xml`, `package.json`)

| Area | Version / fact |
|---|---|
| Backend framework | Spring Boot 4.1.1 |
| Java | 21 |
| Persistence | Spring Data JPA / Hibernate |
| Database | PostgreSQL driver |
| Migrations | Flyway (`flyway-core`, `flyway-database-postgresql`, `spring-boot-flyway`) |
| Frontend | React 19.3.1 |
| Build | Vite 8.3.4 |
| Map library | MapLibre GL JS `^6.22.0` |

### 2.2 Backend map-domain code present (untracked)

- Entities: `UserLocation`, `MapConsent`, `MapConsentAudit`, `ConsentLinkToken`,
  `LocationVerification`.
- Enums: consent action/scope/actor, audit action, location source/type/visibility,
  verification source/status.
- Repositories: `UserLocationRepository`, `MapConsentRepository`,
  `MapConsentAuditRepository`, `ConsentLinkTokenRepository`,
  `LocationVerificationRepository`.
- Validators: `LocationOwnerValidator`, `MapDomainOwnerValidator`.
- No map controllers, no aggregate service, no privacy service, no consent
  service/controller. There is **no live map API**.

### 2.3 Migrations present

- `V2__create_user_locations.sql` (273 lines) — creates `user_locations` with
  `CREATE TABLE IF NOT EXISTS` and a constraint-adding `DO` block.
- `V3__create_phase1_map_consent_domain.sql` (143 lines) — creates
  `map_consents`, `map_consent_audit`, `consent_link_tokens`,
  `location_verifications` with plain `CREATE TABLE` (not idempotent).
- **No V1 migration exists.**

Recorded checksums from the prior assessment:

- V2: `db0a47b590f4374c1cdbf4876c1b38f25597d5f91e7382187e010c6d6b090944`
- V3: `f072a8a27aef8ef7ff7cc26c5e43088a61f6818038262ad95ac07a59523318b1`

These files must not be edited. Editing them after they are applied in any
environment produces Flyway checksum validation failures.

### 2.4 Flyway/Hibernate configuration (verified)

`backend/src/main/resources/application.yml`:

- `spring.flyway.enabled` default `true`
- `baseline-on-migrate` default `true`
- `baseline-version` default `1`
- `baseline-description` default `existing schema`
- `validate-on-migrate` default `true`
- `spring.jpa.hibernate.ddl-auto` default `update` (`DDL_AUTO`)

`application-dev.yml` repeats the same Flyway block and defaults
`ddl-auto=update` with SQL logging on.

Consequence: Hibernate may create or alter tables, and Flyway may baseline
unknown schemas at V1. Flyway is **not** currently the schema authority.

### 2.5 Security baseline (verified)

`SecurityConfig.java`:

- Stateless sessions, HTTP Basic.
- `csrf.disable()` globally.
- `OPTIONS /**` permitAll.
- `/actuator/health`, `/api/v1/gallery/**`, `/api/v1/registrations/**` permitAll.
- `/api/v1/admin/**` requires `ROLE_ADMIN`.
- `anyRequest().permitAll()`.
- In-memory admin user; password must be ≥16 chars.

`CorsConfig.java`:

- Applies to `/api/**`.
- Allowed methods: `GET, POST, DELETE, OPTIONS, HEAD`.
- **Missing `PATCH` and `PUT`.**
- Allowed headers do not include a CSRF header.

### 2.6 Frontend baseline (verified)

- `/map` route exists in `frontend/src/lib/router.jsx`.
- `frontend/src/pages/MapPage.jsx` exists and uses MapLibre.
- `frontend/src/services/mapService.js` exports `getCommunityAggregates()` which
  always throws `MapDataUnavailableError` — no network call, no fabricated data.
- `maplibre-gl` is a dependency.
- Map chunk is large (~1.09 MB raw, ~301 kB gzip) and triggers a Vite >500 kB
  warning. This is a performance concern for Phase 7.
- `frontend/Dockerfile` passes only `VITE_API_BASE_URL`, not
  `VITE_MAP_STYLE_URL`.
- `frontend/vercel.json` rewrites `/gallery` but not `/map`.

### 2.7 Test baseline

- Backend unit tests excluding the migration Testcontainers test: **34 passed,
  0 failures/errors**.
- The PostgreSQL migration test was not run (no disposable DB permitted in
  Phase 0).
- No frontend tests exist.

### 2.8 Git baseline

- Branch: `main` (tracking `origin/main`).
- 11 modified tracked files and 30 untracked entries at Phase 0 start.
- `docs/` is untracked as a directory.
- Existing modifications are intentional and must be preserved.

---

## 3. Product Scope Decision

### Decision D1 — Initial public map scope

**Recommendation:** Launch with **country-level and state/UT-level aggregates
only**. Do **not** ship city-level aggregate markers, city-level public filters,
individual member markers, or any public member identity/contact data.

**Reasoning:**

- The product goal is community distribution, not member discovery.
- City-level cohorts are small and fragile under k-anonymity. A single city
  bucket plus role breakdown plus complementary suppression will frequently
  collapse to nothing, producing a poor UX or pressure to weaken privacy.
- City identity is the hardest matching problem: GeoNames place ambiguity,
  urban agglomerations, renamed places, and multipart municipal boundaries.
  Country/state matching is tractable first.
- City centroids and city polygons add CRS and geometry complexity that is not
  needed to prove the aggregate pipeline.
- Deferring city scope reduces the number of unresolved privacy and geography
  decisions blocking launch.

**Alternatives considered:**

1. Country + state + city at launch (architecture doc position).
2. Country only.
3. Country + state with city filters that only *narrow* state aggregates
   without rendering city markers.

**Trade-offs:**

- Country/state-only is less visually rich and less locally useful.
- Deferring city may disappoint users who expect local granularity.
- Adding city later requires a place-identity phase and a privacy re-review.

**Risks:**

- Owner may require city at launch for product reasons, invalidating the
  roadmap ordering.
- State/UT boundaries change over time (e.g., new UT formations), requiring
  source-release updates.

**Approval status:** `PROPOSED`. The **city-inclusion decision is `BLOCKED`**
because the existing architecture document explicitly specifies city aggregates
and the Phase 0 brief specifies country/state only. The owner must choose.

**Why city is deferred (explicit rationale for the record):**

- Small-cohort privacy loss at city granularity.
- Role × city intersections almost always fall below the minimum threshold.
- Place identity is not modeled and GeoNames matching is unproven.
- No canonical city/place tables or representative points exist.
- City markers invite re-identification attempts and enumeration pressure.

---

## 4. Canonical Geography Identity Design

### Decision D2 — Canonical identity model

**Recommendation:** Use **UUID primary keys** for canonical country, state/UT,
and place records, with:

- A stable human-readable natural key per entity.
- ISO 3166-1 alpha-2 country codes where available (e.g., `IN`).
- State/UT linked to exactly one canonical country.
- Places linked to a canonical country and, where applicable, a state/UT.
- External identifiers stored separately with **source provenance and source
  release/version**.
- Source releases treated as immutable/append-only with checksums.

Suggested natural keys:

| Entity | PK | Natural key | Notes |
|---|---|---|---|
| Country | UUID | ISO alpha-2 (`IN`) | alpha-3 and numeric as attributes |
| State/UT | UUID | `country_code + state_code` (`IN-UP`) | belongs to one country |
| Place | UUID | `country + state + normalized name` | GeoNames ID as external ID |

**Reasoning:**

- UUIDs decouple internal identity from mutable external codes and display
  names.
- Natural keys keep human-readable, stable references for APIs and imports.
- External IDs with release provenance allow re-import, audit, and rollback
  without corrupting canonical identity.
- This scales to global expansion without schema redesign: add countries, add
  states, add places; no polymorphic supertype required.

**Alternatives considered:**

1. Use ISO codes / string keys as primary keys (current
   `LocationVerification` style).
2. Use a single polymorphic `geography` table with a type discriminator.
3. Use integer surrogate keys.

**Trade-offs:**

- UUIDs are larger and less readable in logs.
- Dual identity (UUID + natural key) requires uniqueness discipline.
- String canonical IDs are simpler but brittle if codes change or sources
  disagree.

**Risks:**

- `LocationVerification` currently stores canonical IDs as `VARCHAR(20/30/50)`
  with no foreign keys. A future migration must reconcile these columns with
  UUID-based canonical tables, or define a deliberate code-based mapping.
- GeoNames IDs are source-scoped and can be deprecated; uniqueness must be
  defined per source release.

**Approval status:** `PROPOSED`.

### Decision D2a — Typed tables vs polymorphic geography

**Recommendation:** Use **typed tables and typed foreign keys** for external
IDs, aliases, point provenance, and import candidates. Do not create a shared
polymorphic `geography_type/geography_id` reference that PostgreSQL cannot
enforce.

**Reasoning:** Referential integrity, simpler queries, clearer migrations, and
no dangling polymorphic references from imports or admin tools.

**Alternatives:** Polymorphic supertype; application-only polymorphism.

**Trade-offs:** More tables and some repetition across country/state/place.

**Risks:** Table proliferation; must keep typed tables consistent.

**Approval status:** `PROPOSED`.

---

## 5. Geographic Source and Licensing Assessment

### Decision D3 — Source datasets

**Recommendation:** Use **geoBoundaries** for India ADM0/ADM1 boundaries and
**GeoNames** for India place identity/aliases, subject to legal approval.

#### geoBoundaries (boundaries, representative points)

- Intended use: India ADM0 (country) and ADM1 (state/UT) polygons.
- Required provenance: snapshot ID, collection (`gbOpen`), artifact URL,
  SHA-256 checksum, boundary ID, reference year, source update date, license
  identifier/URL, attribution text.
- Recorded snapshot from prior work:
  `1c423398df24ddf6e730b116567d2181c9782778d0459c3f3b76ca2f9f12b6bc`.
- Licensing: the candidate license is **CC BY 2.5 India**; commercial use and
  attribution terms require human/legal confirmation.
- Suitability: good for ADM0/ADM1 polygons; must validate geometry, multipart
  states, and island territories.

#### GeoNames (place identity and aliases)

- Intended use: India place identities, alternate names, and matching support.
- Required provenance: dump URL, download version/modified date, `geonameid`,
  alternate-name data, CC BY 4.0 reference, attribution text.
- **Coordinates must never be imported as canonical centroids or public
  aggregate points.** Coordinates are for identity matching only.
- Suitability: strong for names/aliases; not a boundary or centroid source.

**Reasoning:** geoBoundaries provides administrative polygons suitable for
representative-point derivation; GeoNames provides the name/alias vocabulary
needed for registration matching. Separating their roles avoids using
point data as boundary data.

**Alternatives considered:**

1. Natural Earth (lower resolution, weaker India ADM1 fidelity).
2. Survey of India / official government boundaries (authoritative but access
   and licensing constraints).
3. Commercial geocoder datasets (cost, terms, lock-in).
4. OpenStreetMap extracts (license share-alike obligations, heavy processing).

**Trade-offs:**

- Two sources means two provenance models and two update cadences.
- geoBoundaries resolution may not match official SOI boundaries.
- GeoNames has duplicate/ambiguous names requiring review.

**Risks:**

- **Licensing is not approved.** CC BY 2.5 India and CC BY 4.0 impose
  attribution and possibly share-alike/commercial conditions that must be
  confirmed.
- Source releases change; without pinned snapshots and checksums, results are
  not reproducible.
- Boundary disputes/political sensitivity for certain regions.

**Approval status:** `PROPOSED` for source selection. **Licensing/commercial-use
approval is `BLOCKED`** pending legal confirmation. Import is not authorized.

**Update strategy (proposed):** Pin source releases by version + checksum; treat
releases as immutable; import into staging; require review before promoting to
canonical; never overwrite canonical rows by display name.

---

## 6. CRS and Representative-Point Recommendation

### Decision D4 — Calculation CRS

**Recommendation:** Use **EPSG:6933 (WGS 84 / NSDC EASE-Grid 2.0 Global)** as the
initial **calculation CRS** for country/state representative points, with a
mandatory benchmark against an **India-focused Albers Equal Area Conic** before
final sign-off. Store final coordinates in **EPSG:4326 (WGS84)**.

**Reasoning:**

- The required property for representative-point derivation is **equal-area**;
  EPSG:6933 is a standard, globally valid, WGS84-based equal-area projection
  with no custom parameters.
- It is supported by JTS/PROJ/PostGIS, simplifying provenance and
  reproducibility.
- It scales to future global expansion without a CRS redesign.
- Shape distortion over India is larger than a national conic, but for interior
  point derivation and containment re-validation in EPSG:4326, this is
  acceptable.

**India-focused alternative:** An Albers Equal Area Conic with India-appropriate
standard parallels (roughly 12.5°N and 26.5°N) reduces linear distortion. It has
no standard EPSG identifier, so it requires a stored WKT/PROJ definition and
custom provenance. It is the recommended **benchmark and fallback**, not the
initial default.

**Comparison:**

| Criterion | EPSG:6933 | India Albers (custom) |
|---|---|---|
| Equal-area | Yes | Yes |
| India distortion | Moderate shape distortion | Lower |
| Standard/EPSG | Yes | No (custom WKT/PROJ) |
| Reproducibility | High | High only if parameters pinned |
| Global expansion | Native | Needs per-region CRS |
| Implementation complexity | Low | Medium |
| Multipart handling | Component selection required | Component selection required |

**Proposed methodology (unchanged in intent):**

1. Store final coordinates in EPSG:4326.
2. Calculate in the approved projected CRS.
3. Select the largest valid polygon component.
4. Derive an interior representative point (not a naive centroid).
5. Transform back to EPSG:4326.
6. Verify the point lies inside the original geometry/component.
7. Round only after containment validation.
8. Persist algorithm version, CRS authority/ID/WKT, source geometry checksum,
   source release, library + version, and derivation timestamp.

**Validation criteria (must pass before CRS sign-off):**

- Point inside the selected component in EPSG:4326 (robust point-in-polygon).
- Not inside a hole or enclave.
- Stable across library versions within a documented tolerance.
- Multipart states: largest-component selection with documented tie-break.
- Distant islands/antimeridian: component-level handling, never a global
  centroid.
- EPSG:6933 vs India Albers displacement measured and documented.

**Alternatives considered:** Web Mercator (EPSG:3857 — rejected, not equal-area),
India Albers (benchmark), UTM zones (rejected, multi-zone distortion),
PostGIS `ST_PointOnSurface` only (insufficient provenance without CRS control).

**Trade-offs:** EPSG:6933 is simpler but slightly more distorted over India;
India Albers is better locally but custom and less portable.

**Risks:** Selecting a CRS without benchmarking could produce points that fall
outside narrow or multipart states; custom CRS provenance could be lost.

**Approval status:** `PROPOSED`. **Final CRS sign-off is `BLOCKED`** pending the
benchmark evidence above. EPSG:6933 is **not** auto-approved.

---

## 7. Canonical Member-Geography Ownership Recommendation

### Decision D5 — Single authoritative member geography

**Recommendation:** Introduce a dedicated **member-to-canonical-geography
association** (working name `member_geography`) as the single source of truth
for aggregate eligibility. Narrow the roles of the existing models:

- `UserLocation` → free-text labels, private/public coordinates, visibility,
  visibility consent. **Not** the canonical identity owner.
- `LocationVerification` → administrative verification workflow/status and a
  reference to the canonical association. **Not** the canonical identity owner.
- `member_geography` → canonical country/state/place FKs, match status,
  confidence, source release. **The** canonical identity owner.

**Reasoning:**

- `UserLocation` mixes free text and coordinates with display/visibility; it
  cannot be a reliable canonical key.
- `LocationVerification` conflates "where the member is canonically" with
  "whether an admin approved it." Aggregate eligibility should depend on
  canonical geography + consent, not on admin verification.
- A dedicated association lets matching and verification evolve independently
  and gives aggregation one table to join.
- It avoids two competing canonical sources.

**Alternatives considered:**

1. **`UserLocation` as canonical.** Would require adding canonical FK columns
   and mixing concerns. Rejected.
2. **`LocationVerification` as canonical.** Minimal schema churn, but couples
   aggregation to verification and leaves `UserLocation` as a competing source.
   Rejected as the sole owner.
3. **Dedicated association.** Recommended.

**Trade-offs:**

- Adds a new table and a migration phase.
- Requires backfilling/matching existing registrations.
- Requires `LocationVerification` to reference it rather than duplicate IDs.

**Risks:**

- If both `LocationVerification` canonical strings and `member_geography` FKs
  coexist, they can drift. The implementation must make one authoritative and
  treat the other as derived/legacy.
- Matching existing registrations is error-prone; ambiguous matches must go to
  review, never auto-assign.

**Approval status:** `PROPOSED`. **Ownership choice is `BLOCKED`** until the
owner confirms the dedicated-association approach versus reusing an existing
table.

**Existing registration matching (proposed, no data changes):**

- Read-only match of free-text country/state/city to canonical geography.
- Store candidate + confidence + source; require review for ambiguity.
- **Never** rewrite original registration free-text.
- **Never** infer consent from a match.
- Unmatched/ambiguous members are excluded from aggregates until resolved.

---

## 8. Consent and Privacy Architecture

### Decision D6 — Aggregate consent and privacy controls

**Recommendation:** Adopt the following policy and controls.

**Consent policy:**

- Aggregate consent defaults to **false**.
- Existing members are **not** auto-opted-in.
- Aggregate consent is independent of location visibility.
- Location verification does **not** grant consent.
- Individual member markers remain disabled.
- No public exact coordinates, emails, phone numbers, internal owner UUIDs, or
  consent metadata.
- Partner/Organisation office publication requires separate
  professional-location consent and verification.
- Learner/Expert residential public visibility is prohibited.

**Privacy controls:**

- Minimum cohort threshold: **5**.
- Count bands: `5-9`, `10-24`, `25-49`, `50-99`, `100+`.
- Complementary suppression.
- Apply all filters/intersections **before** thresholding.
- Differencing protection for overlapping queries.
- Stable snapshot per response.
- Rate limiting and audit logging.
- Cache invalidation on consent/location revocation.

**Reasoning:** Explicit opt-in is the only defensible default for publishing
location-derived community data. Threshold + bands + complementary suppression +
snapshot consistency reduce, but do not eliminate, re-identification risk.

**Alternatives considered:**

1. Opt-out consent. Rejected — unsafe default.
2. Exact counts with threshold only. Rejected — differencing leaks.
3. Differential privacy at launch. Deferred — added complexity; revisit if
   arbitrary viewport queries or enumeration pressure appear.

**Trade-offs:** Suppression yields empty/sparse UI in low-density regions; bands
reduce precision; caching adds staleness.

**Risks:**

- **Threshold-only privacy is not a guarantee.** Repeated adaptive queries,
  overlapping filters, and small complements can still leak. The snapshot,
  complement, and differencing rules mitigate but do not prove safety.
- Consent revocation must invalidate caches or a revoked member may appear
  briefly.
- Aggregation over the four registration tables directly risks inconsistent
  eligibility; a single canonical association is safer.

**Approval status:** `PROPOSED`.

**Limitations of threshold-only privacy (explicit):** A threshold of 5 does not
protect against an attacker who combines multiple overlapping queries, knows
side information about members, or observes changes over time. Banding and
complementary suppression raise the cost but are not formal guarantees.
Differential privacy or query auditing is required if the threat model grows.

---

## 9. Aggregate Backend Architecture

### Decision D7 — Public aggregate API

**Recommendation:** Implement two public, **GET-only** endpoints:

- `GET /api/v1/map/aggregates`
- `GET /api/v1/map/filter-options`

**Behavior:**

- Return only approved aggregate information.
- Use canonical geography representative points.
- Never return individual records, member coordinates, or owner UUIDs.
- Apply all filters before privacy suppression.
- Use PostgreSQL `GROUP BY` over the canonical member-geography association
  joined to active consent (not the four registration tables directly).
- Short-lived, already-suppressed DTO caching.
- Explicit GET-only security matchers so future `POST/PUT/PATCH/DELETE` map
  endpoints are not accidentally public.

**Reasoning:** A single canonical association gives consistent eligibility and
simpler SQL. GET-only matchers prevent accidental exposure of future write
endpoints. Caching only suppressed DTOs avoids caching raw counts.

**Alternatives considered:**

1. Aggregate directly over the four registration tables. Rejected — inconsistent
   free-text geography and duplicate logic.
2. Aggregate over `LocationVerification` strings. Rejected — no FKs, mixes
   verification with identity.
3. Materialized views refreshed on consent change. Viable later; more moving
   parts at launch.

**Trade-offs:** Requires the canonical association first; `GROUP BY` over a join
needs indexes; cache invalidation adds complexity.

**Risks:** Query plans degrade as data grows; cache staleness after revocation;
filter-options endpoint could leak existence of small cohorts if not gated by
the same suppression rules.

**Approval status:** `PROPOSED`.

**Endpoint contract notes (proposed, not implemented):**

- `aggregates` supports `country`, `state`, `role`, `level` (and `city` only if
  D1 is approved for city).
- `filter-options` returns only values with a privacy-safe bucket.
- Errors use the existing `ApiError` shape.
- Status codes: `200`, `400`, `429`, `500`.

---

## 10. Security and Admin Architecture

### Decision D8 — Admin auth, CSRF, and consent-token security

**Recommendation:** Move admin writes to a **stateful administrator session**
with Spring Security CSRF enabled, secure HTTP-only SameSite cookies, HTTPS-only,
short timeout, `ROLE_ADMIN`, and an explicit origin/CORS allowlist.

**Reasoning:** The current `csrf.disable()` + stateless HTTP Basic design is
acceptable for machine-to-machine reads but unsafe for browser-based admin
writes (consent grant/revoke, location verification). A session + CSRF token is
the standard safe pattern.

**Alternatives considered:**

1. Keep HTTP Basic + `csrf.disable()`. Rejected for browser writes.
2. HTTP Basic + custom `X-CSRF-Token` + Origin/Referer validation. Acceptable
   interim fallback only.
3. OAuth/OIDC admin identity provider. Stronger but heavier; possible later.

**Consent-token security (proposed):**

- 256-bit cryptographically secure random token.
- Store **SHA-256 hash only**.
- 15–30 minute expiry.
- One-time use.
- Scope-bound (`AGGREGATE` only).
- No raw token in logs or audit records.
- Audit grant/revoke events (actor, action, scope, policy version, correlation
  ID, timestamp).

**Trade-offs:** Sessions add server state and cookie handling; CSRF requires
frontend token plumbing; hashed tokens require careful email delivery.

**Risks:**

- Existing CORS config lacks `PATCH`/`PUT` and a CSRF header — must be corrected
  before admin verification endpoints work.
- `anyRequest().permitAll()` means any new non-`/api/v1/admin/**` write endpoint
  is public by default. Explicit matchers are mandatory.
- The public consent-confirm endpoint is an unauthenticated `POST`; it must be
  token-authorized, rate-limited, and non-enumerable.

**Approval status:** `PROPOSED`. **Admin auth model is `BLOCKED`** pending owner
choice between stateful session (recommended) and interim Basic+CSRF.

---

## 11. Flyway Migration Recovery/Adoption Strategy

### Decision D9 — Migration authority and recovery

**Recommendation:** Treat Flyway as the eventual schema authority, but **do not
add or edit migrations** until a read-only environment inventory establishes the
real state. Use an explicit bootstrap/adoption process, **no retroactive V1
migration**, and move to `ddl-auto=validate` only after full verification.

**Reasoning:** The repository cannot prove which environment has which schema.
`baseline-on-migrate=true` can silently baseline an unknown schema; `ddl-auto=update`
lets Hibernate create tables Flyway does not know about; V3 is not idempotent.
Any new migration added now could collide with existing partial state.

**Non-negotiables:**

- Do not modify V1 (none exists), V2, or V3.
- Do not create a real V1 migration that conflicts with existing baseline rows.
- Do not auto-baseline an unknown schema.
- No data-loss migration.
- Rollback is forward-fix + backup restore; never delete history rows to retry.

### 11.1 Seven database states

| # | State | Detection (read-only) | Recommended action | Stop condition |
|---|---|---|---|---|
| 1 | Fresh empty DB | No tables, no `flyway_schema_history` | Run explicit fresh-bootstrap: create complete schema, record baseline V1 + V2/V3 as applied, then V4+ | Bootstrap not reviewed |
| 2 | Existing DB, no Flyway history | App tables exist, no history table | Preflight tables; if they match known schema, baseline at the correct version; else stop | Schema mismatch or unknown tables |
| 3 | Baselined at V1 | History has V1 baseline row | Validate; apply V2 only if absent; V3 only if absent | Checksum/validation failure |
| 4 | V2 applied | History has V2 | Validate V2; apply V3 if absent | V2 shape/constraint mismatch |
| 5 | V2 + V3 applied | History has V2, V3 | Validate both; continue at V4 | Checksum mismatch |
| 6 | Partially created V3 tables | Some V3 tables exist, history incomplete | Stop; compare each table/constraint; repair plan; never auto-continue | Any partial/unknown object |
| 7 | Unexpected/inconsistent history | Failed/out-of-order/checksum-mismatch rows | Stop; operator repair plan; backup first | Any unresolved inconsistency |

**Important:** For PostgreSQL, Flyway runs each migration in a transaction, so a
genuine partial V3 is unlikely from Flyway itself. Partial state more likely
comes from manual DDL or `ddl-auto=update`. This must be checked, not assumed.

### 11.2 Fresh-install strategy

Use a **separate bootstrap command/deployment job**, not `baseline-on-migrate`
on an unknown DB:

1. Create the complete pre-existing schema (Learner, Expert, Partner,
   Organisation, Gallery, and other existing entities).
2. Create `user_locations` (V2) and consent tables (V3).
3. Insert Flyway history: V1 baseline + V2/V3 applied.
4. Let normal startup apply V4+ only.

A real `V1__*.sql` must **not** be added retroactively, because existing
databases may already carry a V1 baseline row and V2/V3 tables.

### 11.3 Transition to `validate`

Keep `ddl-auto=update` until:

- Fresh V1-equivalent schema exists and is reproducible.
- V2/V3 match JPA mappings.
- All seven states are verified.
- PostgreSQL integration tests pass.
- Expression indexes are verified.
- No Hibernate-only DDL remains.

Then switch to `validate`.

**Alternatives considered:** Retroactive real V1 (rejected); keep
`baseline-on-migrate` permanently (rejected — unsafe); rely on Hibernate forever
(rejected — not reproducible).

**Trade-offs:** Manual bootstrap is more work; `validate` may surface latent
mismatches.

**Risks:** **Highest-risk area.** Wrong baseline or re-run can duplicate tables or
fail startup. Environment state is unknown.

**Approval status:** `BLOCKED` — requires a read-only environment inventory and
owner approval of the bootstrap process. Disposable DB approval is also
`BLOCKED`.

---

## 12. Documentation Contradictions

The existing `docs/HYBRID_COMMUNITY_MAP_ARCHITECTURE.md` is useful but contains
stale or conflicting statements. It was **not rewritten** in Phase 0. Required
corrections are recorded here instead.

| # | Contradiction | Architecture doc says | Working tree / Phase 0 says | Resolution |
|---|---|---|---|---|
| C1 | City scope | Country, state, **city** aggregates | Brief: country/state only | Owner decision; city deferred (D1) |
| C2 | Map existence | "current frontend has no MapLibre dependency and no `/map` route" | MapLibre + `/map` + `MapPage` exist | Doc is stale; correct to "map shell exists, data stubbed" |
| C3 | `/map` route | "future route is `/map`" | Route already implemented | Doc is stale |
| C4 | V2/V3 status | Describes V2/V3 as planned/Phase 1 | V2/V3 exist as untracked files; V3 = consent domain | Doc must reflect actual files and unconfirmed deployment |
| C5 | Migration numbering | §10 says "V3 consent tables, V4 tokens" | Actual V3 already contains tokens + verification | Doc §10 is outdated vs §15 V4–V7 plan |
| C6 | Candidate tables | §15 prefers typed candidate tables | Earlier text implies generic candidates | Typed tables are the decision (D2a) |
| C7 | Source checksums | §15 lists geoBoundaries snapshot | No checksums for all artifacts; GeoNames checksum absent | Must record per-artifact SHA-256 |
| C8 | CRS provenance | §15 recommends EPSG:6933 "if approved" | No CRS/algorithm provenance stored anywhere | D4 requires provenance fields |
| C9 | Member geography owner | §2.5 `LocationVerification` holds canonical IDs | §15.7 says add canonical FKs to "future location verification mapping" | Conflicting; D5 recommends dedicated association |
| C10 | Canonical IDs | §4.1 uses `IN`, `IN-UP` strings | D2 recommends UUID PK + natural keys | Reconcile `LocationVerification` columns |
| C11 | Map data availability | Implies aggregates available | `mapService.js` always throws | Doc must state no live data path |
| C12 | CORS | Not addressed | CORS missing `PATCH`/`PUT` | Must fix before admin writes |
| C13 | Admin CSRF | §8.3 says Basic+CSRF unacceptable | Code disables CSRF globally | Must implement session+CSRF (D8) |
| C14 | Deployment guide | README references `DEPLOYMENT_GUIDE.md` | File missing | Create or remove reference in a later docs phase |
| C15 | Vercel `/map` rewrite | Not addressed | `vercel.json` rewrites only `/gallery` | Must add `/map` or document Docker-only hosting |

**Decision on the architecture document:** Do **not** edit it in Phase 0. The
corrections above are authoritative for implementation planning. A later,
separate documentation phase may apply them while preserving useful content.

---

## 13. Risks and Unresolved Decisions

### 13.1 Risk register

| ID | Risk | Severity | Mitigation |
|---|---|---|---|
| R1 | Unknown DB/Flyway state | Critical | Read-only inventory before any migration |
| R2 | V3 non-idempotent / partial tables | High | Stop-and-repair; no auto-baseline |
| R3 | `ddl-auto=update` masks schema drift | High | Move to `validate` after verification |
| R4 | Threshold-only privacy leaks | High | Snapshot, complement, differencing, rate limit; consider DP later |
| R5 | City scope unresolved | High | Owner decision before Phase 2 |
| R6 | Licensing unapproved | High | Legal confirmation before import |
| R7 | Competing member geography sources | Medium | Single canonical association (D5) |
| R8 | CSRF disabled for admin writes | High | Session + CSRF (D8) |
| R9 | CORS missing PATCH/PUT | Medium | Fix before admin verification |
| R10 | Map bundle size (~1.09 MB) | Medium | Code-split MapLibre in Phase 7 |
| R11 | GeoNames ambiguity | Medium | Review queue; no auto-assign |
| R12 | Boundary/political sensitivity | Medium | Legal + product review of source |
| R13 | Stale cache after revocation | Medium | Generation-based invalidation + DB eligibility check |
| R14 | Unused individual-discovery queries | Medium | Remove or gate `findPublicLocations*` before launch |
| R15 | `DEPLOYMENT_GUIDE.md` missing | Low | Documentation phase |
| R16 | No frontend tests | Medium | Add in Phase 7 |
| R17 | Vercel `/map` rewrite missing | Low | Config fix in Phase 7/8 |

### 13.2 Unresolved decisions blocking Phase 1

1. **City scope** — country/state only vs country/state/city (D1).
2. **Environment database state** — actual Flyway history and schema per
   environment (D9).
3. **Disposable database approval** — needed to run migration Testcontainers
   tests.
4. **Flyway bootstrap approval** — separate bootstrap vs other adoption path.
5. **Canonical member-geography ownership** — dedicated association vs reuse
   (D5).
6. **Canonical PK reconciliation** — how `LocationVerification` VARCHAR IDs map
   to UUID canonical tables (D2).
7. **CRS final approval** — EPSG:6933 vs India Albers after benchmark (D4).
8. **Source licensing** — geoBoundaries and GeoNames commercial/attribution
   terms (D3).
9. **Admin auth model** — stateful session vs interim Basic+CSRF (D8).
10. **Cache and rate-limit backend** — in-memory vs Redis vs gateway.
11. **JTS/PostGIS approval** — geometry library and whether PostGIS is allowed.
12. **Email provider** — consent-link delivery and verified sender domain.

---

## 14. Explicit Decisions Requiring Owner Approval

No decision below is `APPROVED`. Each requires an explicit owner response.

| Decision | Recommendation | Status | Owner must decide |
|---|---|---|---|
| D1 Initial scope | Country + state/UT only | `PROPOSED` / city `BLOCKED` | Include city at launch? |
| D2 Canonical identity | UUID PK + natural keys + external IDs | `PROPOSED` | Approve identity model |
| D2a Typed tables | Typed FKs, no polymorphism | `PROPOSED` | Approve |
| D3 Sources | geoBoundaries + GeoNames | `PROPOSED` / license `BLOCKED` | Approve sources + licensing |
| D4 CRS | EPSG:6933 initial, India Albers benchmark | `PROPOSED` / final `BLOCKED` | Approve CRS after benchmark |
| D5 Member geography | Dedicated `member_geography` | `PROPOSED` / `BLOCKED` | Approve ownership |
| D6 Consent/privacy | Opt-in, threshold 5, bands, suppression | `PROPOSED` | Approve policy |
| D7 Aggregate API | Two GET-only endpoints | `PROPOSED` | Approve contracts |
| D8 Security | Session + CSRF; hashed one-time tokens | `PROPOSED` / auth `BLOCKED` | Approve admin model |
| D9 Flyway | Bootstrap + no retroactive V1 + validate | `BLOCKED` | Approve after inventory |

**Approval protocol:** the owner records `APPROVED` (with date and approver) in a
follow-up document or in this report's decision table. Until then, nothing is
approved.

---

## 15. Dependency-Ordered Implementation Roadmap

Phases must proceed in order. Each phase lists prerequisites, deliverables,
likely files/modules, tests, privacy/security checks, acceptance criteria, stop
conditions, and non-goals. **No phase is started in Phase 0.**

### Phase 0 — Architecture finalization (this report)

- Prerequisites: repository read-only assessment.
- Deliverables: this decision report.
- Files: `docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md`.
- Tests: none (documentation).
- Privacy/security checks: decisions recorded, none implemented.
- Acceptance: 16 sections present; statuses explicit; no code changed.
- Stop conditions: none.
- Non-goals: implementation, migrations, DB access.

### Phase 1 — Flyway feasibility and environment inventory

- Prerequisites: D1 scope decision; owner approval to inspect environments
  read-only.
- Deliverables: per-environment schema/Flyway history inventory; bootstrap
  design; disposable-DB test plan; go/no-go report.
- Files: docs + read-only scripts (no app code); possibly a `docs/` inventory.
- Tests: migration Testcontainers matrix for the seven states (requires
  disposable DB approval).
- Privacy/security checks: no PII in inventory output; credentials not logged.
- Acceptance: all seven states mapped; bootstrap approved; no migration run
  against real data.
- Stop conditions: unknown schema, checksum mismatch, no disposable DB.
- Non-goals: adding V4+ migrations, changing V2/V3, `ddl-auto=validate`.

### Phase 2 — Canonical country/state/UT schema

- Prerequisites: Phase 1 complete; D2/D2a approved.
- Deliverables: `geo_source_releases`, `geo_countries`, `geo_states` (V4);
  repositories; uniqueness/constraints.
- Files: new migration + entities/repos/tests.
- Tests: constraint, uniqueness, FK, ISO validation.
- Privacy/security checks: no member data in canonical tables.
- Acceptance: schema reproducible on fresh DB; constraints enforced.
- Stop conditions: Flyway not authoritative; schema conflicts.
- Non-goals: places, aliases, import pipeline, member matching.

### Phase 3 — Geographic artifacts and representative points

- Prerequisites: Phase 2; D3 licensing; D4 CRS approval; JTS/PostGIS decision.
- Deliverables: pinned source artifacts + checksums; derivation pipeline;
  point provenance tables; validation report.
- Files: importer/derivation module, provenance tables, tests, artifacts
  metadata (not raw large data committed unless approved).
- Tests: containment, multipart, antimeridian, reproducibility, CRS benchmark.
- Privacy/security checks: no member coordinates; source license recorded.
- Acceptance: every ADM0/ADM1 point inside geometry; provenance complete.
- Stop conditions: license unapproved; containment failures unresolved.
- Non-goals: places, member matching, public API.

### Phase 4 — GeoNames places and aliases

- Prerequisites: Phase 2; D3 licensing; approved feature codes.
- Deliverables: `geo_places`, external IDs, aliases, provenance (V5/V6);
  import staging/issues/candidates/reviews (V7).
- Files: migrations, import pipeline, review workflow.
- Tests: dedupe, alias normalization, ambiguity handling, import idempotency.
- Privacy/security checks: GeoNames coordinates never used as centroids.
- Acceptance: India place identities importable with review; no auto-merge.
- Stop conditions: license unapproved; unresolvable ambiguity volume.
- Non-goals: member matching, public API.

### Phase 5 — Registration-to-canonical matching

- Prerequisites: Phases 2–4; D5 ownership approved.
- Deliverables: `member_geography` association; read-only matching job;
  review queue; coverage report.
- Files: association entity/repo, matcher, admin review (read-only first).
- Tests: match accuracy, ambiguity routing, no registration mutation.
- Privacy/security checks: no consent inferred; no free-text rewrite; no PII
  leakage.
- Acceptance: coverage measured; ambiguous cases queued; originals unchanged.
- Stop conditions: D5 unresolved; unacceptable ambiguity.
- Non-goals: consent grant, public aggregates, individual discovery.

### Phase 6A — Consent and location-verification workflows

- Prerequisites: Phase 5; D8 approved; email provider chosen.
- Deliverables: consent grant/revoke, consent-link tokens, audit, location
  verification endpoints; admin session + CSRF.
- Files: services, controllers, security config, CORS fix, tests.
- Tests: token expiry/one-time/scope, grant/revoke, audit, CSRF, origin, policy
  mismatch, verification-without-consent.
- Privacy/security checks: hashed tokens only; no raw token logs; consent
  independent of visibility/verification.
- Acceptance: full audited lifecycle; no consent by default.
- Stop conditions: auth model unresolved; email unavailable.
- Non-goals: public aggregates, individual discovery.

### Phase 6B — Privacy-safe aggregate backend

- Prerequisites: Phase 6A; D6/D7 approved; cache backend chosen.
- Deliverables: `GET /api/v1/map/aggregates`, `GET /api/v1/map/filter-options`,
  privacy engine, caching, rate limiting.
- Files: aggregate service/repo, privacy service, cache, controllers, security
  matchers, tests.
- Tests: threshold boundary, bands, role/complement suppression, fallback,
  differencing, snapshot consistency, cache invalidation, GET-only enforcement,
  no coordinate leakage.
- Privacy/security checks: filters before suppression; suppressed DTOs only in
  cache; rate limits; enumeration detection.
- Acceptance: only aggregate bands returned; no individual data; revocation
  reflected.
- Stop conditions: privacy tests fail; D7 unresolved.
- Non-goals: individual markers, city markers if deferred.

### Phase 7 — Frontend map integration

- Prerequisites: Phase 6B; API contracts stable.
- Deliverables: live `MapPage` data, filters, loading/empty/error states,
  cleanup, responsive layout, bundle optimization.
- Files: `MapPage.jsx`, `mapService.js`, `map.css`, router/nav, Docker/Vercel
  config, frontend tests.
- Tests: filter transitions, suppression/empty/loading/error, cleanup,
  responsive nav; bundle-size budget.
- Privacy/security checks: no member coordinates rendered; only bands; no
  owner IDs in client state/logs.
- Acceptance: map renders aggregate bands; no fabricated data; a11y/responsive.
- Stop conditions: API unstable; bundle budget exceeded without mitigation.
- Non-goals: individual discovery, city markers if deferred.

### Phase 8 — Security, privacy, migration, performance, production validation

- Prerequisites: Phases 1–7.
- Deliverables: security review, privacy review, migration rehearsal, load/perf
  test, production readiness checklist, `ddl-auto=validate` cutover plan.
- Files: docs, test suites, config (validate cutover), CI.
- Tests: full regression, migration matrix, penetration/abuse cases, load tests.
- Privacy/security checks: end-to-end no-PII audit; cache/rate-limit validation;
  CSRF/CORS/origin; token lifecycle.
- Acceptance: all gates pass; owner sign-off; rollback plan documented.
- Stop conditions: any critical security/privacy finding; migration uncertainty.
- Non-goals: individual discovery, unreviewed scope expansion.

---

## 16. Phase Completion Criteria

Phase 0 is complete when all of the following are true:

1. `docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md` exists and contains all 16
   required sections.
2. Every major decision records Recommendation, Reasoning, Alternatives,
   Trade-offs, Risks, and Approval Status.
3. No decision is marked `APPROVED` without explicit owner approval.
4. The documentation contradiction matrix is recorded (Section 12).
5. The seven-state Flyway strategy is recorded (Section 11).
6. The dependency-ordered Phase 0–8 roadmap is recorded (Section 15).
7. No Java, SQL, JSX, CSS, JS, YAML, JSON, Maven, npm, config, migration, or
   environment file was changed.
8. No database was accessed and no migration was executed.
9. V2 and V3 remain byte-for-byte untouched.
10. `git status --short` shows only the new documentation file as a Phase 0
    addition, with all pre-existing working-tree changes preserved.
11. Remaining Phase 1 blockers are explicitly listed (Section 13.2).

**Phase 0 does not authorize Phase 1.** Phase 1 begins only after the owner
resolves the blockers in Section 13.2, at minimum the city-scope decision and the
read-only environment inventory.

---

## Appendix A — Phase 0 change log

- Created: `docs/HYBRID_COMMUNITY_MAP_PHASE0_DECISIONS.md`.
- Modified: none.
- The existing `docs/HYBRID_COMMUNITY_MAP_ARCHITECTURE.md` was **not** edited;
  its required corrections are recorded in Section 12.
- No application, configuration, migration, or database change was made.

## Appendix B — Verification checklist (to be run at end of Phase 0)

- [ ] `git branch --show-current` → `main`
- [ ] `git status --short` → only the new doc added vs Phase 0 baseline
- [ ] V2 checksum unchanged
- [ ] V3 checksum unchanged
- [ ] No DB connection, no migration executed
- [ ] No Java/SQL/JSX/CSS/JS/YAML/JSON/pom/npm changes

**Status: PHASE 0 DECISION REPORT COMPLETE — IMPLEMENTATION NOT STARTED.**
