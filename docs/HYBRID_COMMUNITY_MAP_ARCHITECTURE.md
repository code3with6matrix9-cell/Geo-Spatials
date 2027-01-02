# GEOSPATIALS Hybrid Community Map Architecture

Status: historical architecture specification (partly superseded by the as-built implementation and the V2 discovery map).

> **Superseding note (2027-01-02):** The `/map` route now uses the V2 Google
> Maps public discovery experience documented in
> [V2_PUBLIC_MAP.md](./V2_PUBLIC_MAP.md). The MapLibre aggregate-only frontend
> described below is historical; legacy `/api/v1/map/**` aggregate endpoints
> remain for compatibility.

> **Implementation status (2026-12-16):** This document is retained as the
> architecture specification. Several statements below are now stale. In
> particular, the implementation is **country + state/UT only** (no city
> aggregates or filters), canonical V4/V5 geography tables exist, the map is
> live and GET-only, and the frontend fetches real aggregate data. See
> [HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md](./HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md)
> for the as-built schema, API contracts, privacy behavior, security model,
> test evidence, and blockers. Where this document conflicts with the
> implementation record, the implementation record is authoritative.

This document describes the planning state. It does not describe completed implementation.

## 1. Product Scope

The initial public experience is aggregate-only:

- Visitors see country, state, and city community counts.
- Counts are category-specific and represented as bands.
- The minimum public bucket is five consenting members.
- Individual member discovery is disabled.
- Public profile approval is deferred.
- Learner and expert individual markers are deferred.
- Partner and organisation individual markers are deferred.

The existing `UserLocation` foundation is not sufficient by itself to represent every consent and verification state. Consent, location visibility, verification, and profile publication must remain separate.

### Navigation

The future Map item must appear immediately after Gallery in the site navigation. The active navigation now implements this requirement; see [HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md](./HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md).

The future route is `/map`. It must use the existing custom History API router conventions.

## 2. Final Domain Model

### 2.1 Existing UserLocation

The existing [UserLocation.java](../backend/src/main/java/com/remosens/geospatials/entity/UserLocation.java) is retained.

It represents:

- Polymorphic owner type and owner ID
- Canonical and displayable geographic labels
- Private exact coordinates
- Approved public/approximate coordinates
- Location type
- Location visibility
- Location source
- Location visibility consent
- Location timestamps

It must not be expanded to represent aggregate consent or individual discovery consent.

The unique `(owner_type, owner_id)` constraint is sufficient for one location per registrant in Phase 1.

### 2.2 MapConsent

Required in Phase 1.

`MapConsent` has one row per `(ownerType, ownerId)` and represents member publication consent.

Fields:

| Field | Type | Purpose |
|---|---|---|
| `id` | UUID | Internal record ID |
| `ownerType` | enum | Existing registrant role |
| `ownerId` | UUID | Existing registration UUID |
| `aggregateConsent` | boolean | Explicit consent to aggregate inclusion |
| `aggregateConsentGrantedAt` | timestamptz | Null unless aggregate consent is active |
| `aggregateConsentRevokedAt` | timestamptz | Null unless aggregate consent was revoked |
| `policyVersion` | varchar | Accepted policy version |
| `createdAt` | timestamptz | Record creation |
| `updatedAt` | timestamptz | Latest mutation |

Defaults:

- `aggregateConsent = false`
- Grant timestamp null
- Revocation timestamp null
- Policy version null

Aggregate consent can exist independently of location visibility.

### 2.3 MapConsentAudit

Required in Phase 1.

Append-only audit record fields:

| Field | Purpose |
|---|---|
| `id` | Audit record UUID |
| `ownerType`, `ownerId` | Consent owner |
| `action` | `GRANT`, `REVOKE`, `REJECT`, or `EXPIRE` |
| `actorType` | `ADMIN`, `SIGNED_LINK_MEMBER`, or `SYSTEM` |
| `actorIdentifier` | Administrator username or non-sensitive correlation ID |
| `scope` | `AGGREGATE` |
| `previousValue` | Previous aggregate consent state |
| `newValue` | New aggregate consent state |
| `policyVersion` | Accepted policy version |
| `correlationId` | Request correlation UUID |
| `createdAt` | Audit timestamp |

Audit records must never contain a raw consent-link token or private address.

### 2.4 ConsentLinkToken

Required in Phase 1 for the approved interim workflow.

Fields:

| Field | Purpose |
|---|---|
| `id` | UUID |
| `ownerType`, `ownerId` | Eligible owner |
| `action` | `GRANT_AGGREGATE` or `REVOKE_AGGREGATE` |
| `scope` | `AGGREGATE` |
| `tokenHash` | SHA-256 of one-time token |
| `policyVersion` | Policy that must be accepted |
| `expiresAt` | Short-lived expiry |
| `usedAt` | One-time use timestamp |
| `revokedAt` | Administrative or system revocation |
| `createdBy` | Administrator identity |
| `createdAt` | Creation timestamp |

Only a hashed token is stored. The raw token is delivered once and is not stored in application logs or audit records.

Initial token lifetime is 30 minutes. The operational default may be reduced.

Initial grant and revoke scopes are both limited to `AGGREGATE`.

### 2.5 LocationVerification

Required in Phase 1.

Location verification records an administrator decision but does not grant consent.

Fields:

- Owner type and owner ID
- Canonical geographic location ID
- `exactLocationStatus`
- `adminVerified`
- `adminVerifiedAt`
- `verifiedBy`
- `verificationSource`
- `rejectionReason`
- `createdAt`
- `updatedAt`

For aggregation, only canonical geography is required. Private exact coordinates are not required for aggregate eligibility.

### 2.6 PublicProfileApproval

Deferred until individual discovery.

It must remain separate from aggregate consent and must not be inferred from location verification or aggregate consent.

### Entities by phase

Required in Phase 1:

- `MapConsent`
- `MapConsentAudit`
- `ConsentLinkToken`
- `LocationVerification`

Deferred:

- `PublicProfileApproval`
- `IndividualDiscoveryConsent` as a separate future field/entity
- Any public member profile or public member slug entity

## 3. Consent and Verification Lifecycle

### 3.1 Aggregate grant

1. Existing location labels are normalized to canonical geography.
2. An administrator or signed consent workflow creates `MapConsent` with `aggregateConsent=false`.
3. The administrator sends a `GRANT_AGGREGATE` signed link.
4. The member opens the link and confirms the policy version.
5. The server verifies the token hash, expiry, owner, scope, and use state.
6. The server transactionally sets aggregate consent true and records an audit event.
7. The aggregate population snapshot and affected cache entries are invalidated.
8. The token is marked used.

Granting aggregate consent does not require location visibility, public coordinates, individual consent, or profile approval.

### 3.2 Aggregate revoke

1. The member or administrator initiates revocation.
2. The server transactionally sets aggregate consent false.
3. The grant timestamp remains history; the revocation timestamp is set.
4. All outstanding grant and revoke tokens for that owner/action are revoked.
5. Audit and cache invalidation occur in the same logical transaction boundary.
6. Public aggregate responses cannot include the member after revocation.

### 3.3 Member-initiated revocation before authentication

Before member authentication exists, use a signed `REVOKE_AGGREGATE` email link.

The process should:

- Require no owner UUID in the public URL.
- Store only the token hash.
- Have a one-time use and short expiry.
- Be limited to aggregate consent revocation.
- Log the action as `SIGNED_LINK_MEMBER`.
- Record the policy version and correlation ID.
- Reject attempts against a different owner.
- Provide a confirmation page after successful revocation.

The member cannot grant or revoke individual discovery in this Phase 1 workflow because individual discovery does not exist.

### 3.4 Administrator revocation

An authenticated administrator can revoke aggregate consent:

- With a reason
- Through an audited transaction
- Without requiring a member-authenticated session
- With immediate cache invalidation

### 3.5 Transaction boundaries

Consent mutation must be atomic with:

- Consent row update
- Token use/revocation update
- Audit record creation
- Cache invalidation publication

Cache invalidation must be best-effort after the database commit. The public service must not rely on cache removal alone; every public query must also enforce database consent eligibility.

### 3.6 Email delivery

Email delivery is an external Phase 1 dependency.

The implementation must:

- Store no raw token in the database
- Not include a raw token in application or access logs
- Use a dedicated signing domain or verified sender
- Mark links as expiring
- Retry transient email delivery failures
- Not expose whether an email address belongs to a registration
- Cancel outstanding grant tokens when a revoke action is issued

## 4. Coordinate and Geographic Semantics

### 4.1 Canonical geographic data

Canonical geography uses two sources:

- A seeded PostgreSQL geographic reference table
- An administrator-approved fallback for ambiguous names

Recommended IDs:

- Country: ISO 3166-1 alpha-2, for example `IN`
- State: stable reference key, for example `IN-UP`
- City: country/state/city key, for example `IN-UP-GHAZIABAD`

Public responses show labels:

- `countryName`
- `stateName`
- `cityName`

Canonical fields in location and consent data must use IDs, not free-text labels.

### 4.2 Geographic reference source

Phase 1 should use a versioned geographic dataset containing:

- Country names and ISO codes
- States/provinces
- Cities
- Administrative IDs
- Representative centroids
- Centroid confidence

The initial source must be approved for production use and licensed appropriately. GeoNames or a mapped postal/geographic dataset may be used only after terms and update strategy are approved.

The application must not infer canonical geography directly from a single arbitrary geocoder response.

### 4.3 Centroid lookup

Aggregates use:

- City centroid for city-level buckets
- State centroid for state fallback
- Country centroid for country fallback

The centroid source must be independent of private exact coordinates.

Centroids are the reference level of the geographic bucket. They must not be interpreted as member locations.

### 4.4 Normalization

Normalization rules:

- Trim whitespace
- Unicode-normalize names
- Case-fold for matching
- Remove punctuation for lookup keys
- Preserve the canonical display label
- Do not silently merge homonymous cities across states
- Include country and state when resolving a city

Example:

- Input: `ghaziabad, uttar pradesh, india`
- Canonical: `IN-UP-GHAZIABAD`

### 4.5 Ambiguous or unavailable geography

If a name has multiple matches:

- Do not automatically assign a location
- Store the candidate set and source
- Return an administrative review state
- Do not expose the location in aggregates

If no canonical match exists:

- Mark verification pending
- Exclude the location from aggregate queries
- Do not use the member’s exact coordinate as an aggregate fallback

### 4.6 Coordinate lifecycle

Phase 1 coordinates:

| Coordinate type | Meaning | Public aggregate use |
|---|---|---|
| Exact private coordinates | Optional precise location | Never public |
| Public learner/expert approximate coordinate | Future individual discovery only | Not used by aggregates |
| Professional office coordinate | Future individual discovery only | Not used by aggregates |
| City centroid | Geographic reference centroid | Public only at city bucket level |
| State centroid | Geographic reference centroid | Public fallback |
| Country centroid | Geographic reference centroid | Public fallback |

Numerical inequality between exact and public coordinates is not a privacy guarantee. No random offsets are used.

For aggregates, canonical geography and consent are sufficient. An individual public coordinate is not required and must not be read by aggregate APIs.

## 5. Aggregation Privacy Algorithm

### 5.1 Fixed hierarchy

The only supported hierarchy is:

1. Country
2. State within country
3. City within state and country

Supported combinations:

- Country
- Country + role
- Country + state
- Country + state + role
- Country + state + city
- Country + state + city + role

Postcode, radius, arbitrary viewport, and institution-level public filters are prohibited.

### 5.2 Consistent population snapshot

Every public aggregate request uses a snapshot:

- A `snapshotId`
- A snapshot timestamp
- A PostgreSQL repeatable-read transaction or a precomputed snapshot key
- The same eligible population for all buckets in that response

The snapshot must include aggregate consent, canonical geography, and role.

No public response should combine values from different consent states or refresh intervals.

### 5.3 Eligibility

A member is eligible for a snapshot if:

- `MapConsent.aggregateConsent = true`
- Aggregate grant is active
- No revocation timestamp is newer than the grant
- The owner exists
- Canonical country is assigned
- State/city assignments are valid for the requested level
- A geographic reference centroid exists
- The location is not marked excluded by administrator verification

Location `visibility=PRIVATE` does not disqualify an aggregated member. Aggregate consent and canonical geography are independent of individual public location visibility.

### 5.4 Threshold and bands

The minimum detailed bucket is 5.

Initial bands:

- `5-9`
- `10-24`
- `25-49`
- `50-99`
- `100+`

Every result is calculated from the exact private population snapshot, then:

1. Apply the threshold.
2. Apply role/category suppression.
3. Apply complement suppression.
4. Apply geographic fallback.
5. Convert exact counts to bands.

### 5.5 Role and category suppression

For role `R` in geographic bucket `G`:

- Return `R` only when `count(G,R) >= 5`.
- Return no role breakdown for buckets where the overall bucket is below 5.
- Suppress a role category if its complementary population in the same bucket is below 5.

### 5.6 Complementary suppression

For any returned group or category:

- Calculate the complement of the exact filter in the same snapshot.
- If the complement contains fewer than five eligible members, suppress the original result.
- Do not release partial category counts if subtracting categories could expose a hidden count.

Example:

```text
Ghaziabad learners = 5
Ghaziabad non-learners = 3
```

The learner result is suppressed because the complement is less than five.

Example:

```text
Ghaziabad learners = 5
Ghaziabad non-learners = 25
```

The learner result may be returned as `5-9`, subject to geographic fallback and overlap checks.

### 5.7 Geographic fallback

For requested city `C`:

1. Return city only if city count and complementary population satisfy the privacy rules.
2. Otherwise aggregate to state `S`.
3. Return state only if state count and complement satisfy the rules.
4. Otherwise aggregate to country.
5. Suppress entirely if country is below threshold or complement-safe.

No fallback can disclose the suppressed city by name or centroid.

### 5.8 Overlapping-query differencing

Before returning a result, calculate whether overlapping queries enable a count difference smaller than five.

Rules:

- Reject category results where a two-category union and individual category difference could reveal fewer than five members.
- Do not return exact count boundaries.
- Apply uniform rounding/banding to compatible snapshot results.
- Suppress both the original and complementary bucket if either difference would reveal a sensitive unit.
- Maintain a cached result set for the snapshot so overlapping requests return the same bands.

Example:

```text
Query A: Ghaziabad all roles = 10
Query B: Ghaziabad experts = 6
Difference = 4
```

If the difference identifies fewer than five non-experts, suppress the expert category or roll both query responses to a safer level.

### 5.9 Count-band leakage

Count bands reduce resolution but do not guarantee privacy.

Additional controls:

- Do not expose exact integer counts.
- Do not expose city or state labels that correspond to a suppressed category.
- Do not expose a member coordinate.
- Do not return more precise bounds for zero, one, or two-member differences.
- Re-evaluate all query combinations against the complete snapshot.
- Keep exact counts only in a server-side service.

### 5.10 Limitations

Caching, thresholds, and count bands do not guarantee privacy under unlimited adaptive querying.

Differential privacy is a future enhancement if:

- Arbitrary viewport queries are introduced.
- Exact or narrow count bands are permitted.
- Public traffic can support systematic enumeration.
- Privacy legislation or a formal privacy review requires output noise.

For the initial launch, controlled query combinations, fixed hierarchy, thresholding, complement suppression, snapshot consistency, and rate limiting are required.

### 5.11 Cache behavior

Aggregate responses can be cached for 60 seconds.

On grant or revoke:

- Advance the aggregate generation number.
- Invalidate country/state/city cache keys affected by the owner.
- If owner geography is unknown before mutation, invalidate the role-specific and country-wide aggregate namespace.
- Public queries must additionally enforce database eligibility, so stale cache data cannot expose a revoked member.

The cache stores only already-suppressed, public-safe DTOs.

### 5.12 Rate limiting and enumeration detection

Public aggregate endpoints:

- Initial limit: 60 requests per minute per IP
- Initial limit: 600 requests per hour per IP
- 429 response includes `Retry-After`
- Do not expose internal owner or geographic data in the 429 response

The system should alert on:

- More than 20 state/city combinations in five minutes
- Rapid role-filter alternation
- Repeated state/country complements
- Large high-cardinality query sequences
- Automatic collection of filter combinations

Systematic enumeration detection may temporarily challenge or block an IP. It must not change public aggregate values.

## 6. REST API Contracts — Phase 1

### 6.1 Common error structure

All Phase 1 APIs use the existing [ApiError.java](../backend/src/main/java/com/remosens/geospatials/dto/ApiError.java) shape.

```json
{
  "timestamp": "2026-12-15T02:43:07.949Z",
  "status": 400,
  "error": "Bad Request",
  "message": "State requires a valid country.",
  "path": "/api/v1/map/aggregates",
  "fieldErrors": {
    "state": "State requires a valid country."
  }
}
```

`fieldErrors` is omitted or empty for non-validation errors.

### 6.2 Public aggregate endpoint

`GET /api/v1/map/aggregates`

Authentication:

- Public
- No owner identifier

Authorization:

- Anonymous read allowed

Query parameters:

| Parameter | Required | Validation |
|---|---:|---|
| `country` | No | Canonical ISO 3166-1 alpha-2 or exact 80-character country label |
| `state` | No | Requires `country`; canonical state ID or exact label |
| `city` | No | Requires `country` and `state`; canonical city ID or exact label |
| `role` | No | `LEARNER`, `EXPERT`, `PARTNER`, or `ORGANISATION` |
| `level` | No | `COUNTRY`, `STATE`, or `CITY` |

Request DTO:

No request body.

Response DTO:

```json
{
  "snapshotId": "4e6a6f9a-12c4-4ef4-9aa5-f5a0f8e2d14c",
  "snapshotAt": "2026-12-15T02:43:07Z",
  "level": "CITY",
  "filters": {
    "country": {
      "id": "IN",
      "name": "India"
    },
    "state": {
      "id": "IN-UP",
      "name": "Uttar Pradesh"
    },
    "city": null,
    "role": null
  },
  "groups": [
    {
      "country": {
        "id": "IN",
        "name": "India"
      },
      "state": {
        "id": "IN-UP",
        "name": "Uttar Pradesh"
      },
      "city": {
        "id": "IN-UP-GHAZIABAD",
        "name": "Ghaziabad"
      },
      "latitude": 28.6692,
      "longitude": 77.4538,
      "countBand": "25-49",
      "categories": [
        {
          "role": "LEARNER",
          "countBand": "10-24"
        },
        {
          "role": "EXPERT",
          "countBand": "5-9"
        },
        {
          "role": "PARTNER",
          "countBand": "5-9"
        },
        {
          "role": "ORGANISATION",
          "countBand": "5-9"
        }
      ]
    }
  ],
  "suppression": {
    "belowThreshold": 3,
    "fallbackApplied": false
  }
}
```

Privacy restrictions:

- Aggregate consent only
- Canonical geography only
- No exact member coordinate
- No public coordinate requirement
- No individual consent requirement
- No public profile requirement
- Count bands only
- Threshold and complement suppression applied

HTTP status codes:

- `200 OK`
- `400 Bad Request`
- `429 Too Many Requests`
- `500 Internal Server Error`

Cache behavior:

- 60-second public cache
- Cache key includes snapshot generation, hierarchy, filters, and role
- Revocation increments snapshot generation and invalidates affected keys

Rate limit:

- 60 requests/minute/IP
- 600 requests/hour/IP

### 6.3 Public filter-options endpoint

`GET /api/v1/map/filter-options`

Authentication:

- Public

Authorization:

- Anonymous read allowed

Query parameters:

| Parameter | Required | Validation |
|---|---:|---|
| `country` | No | Canonical country ID or label |
| `state` | Conditional | Requires `country` |

Response DTO:

```json
{
  "snapshotId": "4e6a6f9a-12c4-4ef4-9aa5-f5a0f8e2d14c",
  "snapshotAt": "2026-12-15T02:43:07Z",
  "countries": [
    {
      "id": "IN",
      "name": "India"
    }
  ],
  "states": [
    {
      "id": "IN-UP",
      "name": "Uttar Pradesh"
    }
  ],
  "cities": [
    {
      "id": "IN-UP-GHAZIABAD",
      "name": "Ghaziabad"
    },
    {
      "id": "IN-UP-NOIDA",
      "name": "Noida"
    }
  ]
}
```

Only filter values with a privacy-safe aggregate bucket may be returned.

HTTP status codes:

- `200 OK`
- `400 Bad Request`
- `429 Too Many Requests`
- `500 Internal Server Error`

### 6.4 Create aggregate consent link

`POST /api/v1/admin/map/consent-links`

Authentication:

- HTTP Basic administrator session or an approved administrator session
- TLS required

Authorization:

- `ROLE_ADMIN`

Request DTO:

```json
{
  "ownerType": "LEARNER",
  "ownerId": "00000000-0000-0000-0000-000000000001",
  "action": "GRANT_AGGREGATE",
  "policyVersion": "hybrid-map-aggregate-v1",
  "expiresInMinutes": 30
}
```

Validation:

- `ownerType` is one of the four existing roles
- Owner exists in the matching registration repository
- `action` is `GRANT_AGGREGATE` or `REVOKE_AGGREGATE`
- `scope` is always `AGGREGATE`
- Policy version exists
- Expiry is between 5 and 30 minutes
- Existing active token for the same owner/action is revoked

Response DTO:

```json
{
  "tokenRecordId": "d63dba7e-4e77-45a1-9ab2-e3a83be3b76d",
  "ownerType": "LEARNER",
  "ownerId": "00000000-0000-0000-0000-000000000001",
  "action": "GRANT_AGGREGATE",
  "scope": "AGGREGATE",
  "expiresAt": "2026-12-15T03:13:07Z",
  "emailStatus": "QUEUED"
}
```

HTTP status:

- `202 Accepted`
- `400 Bad Request`
- `401 Unauthorized`
- `403 Forbidden`
- `404 Not Found`
- `422 Unprocessable Entity`
- `429 Too Many Requests`
- `500 Internal Server Error`

The raw token is delivered by email and is not returned in this response.

### 6.5 Confirm consent link

`POST /api/v1/map/consent-links/confirm`

Authentication:

- Single-use high-entropy token
- No owner UUID or member password

Authorization:

- Token scope and action

Request DTO:

```json
{
  "token": "opaque-one-time-token-value",
  "policyAccepted": true
}
```

Response DTO:

```json
{
  "scope": "AGGREGATE",
  "action": "GRANT_AGGREGATE",
  "consent": true,
  "confirmedAt": "2026-12-15T02:43:07Z"
}
```

Validation:

- `policyAccepted=true`
- Token hash exists
- Token not expired
- Token not used
- Token not revoked
- Policy version current
- Owner still exists
- Action is valid

HTTP status:

- `200 OK`
- `400 Bad Request`
- `410 Gone`
- `422 Unprocessable Entity`
- `429 Too Many Requests`

Errors:

```json
{
  "timestamp": "2026-12-15T02:43:07Z",
  "status": 410,
  "error": "Gone",
  "message": "This consent link has expired or has already been used.",
  "path": "/api/v1/map/consent-links/confirm",
  "fieldErrors": {}
}
```

The public endpoint must not reveal whether an owner or token exists beyond an appropriate generic invalid-link response.

### 6.6 Verify location

`PATCH /api/v1/admin/map/locations/{ownerType}/{ownerId}/verification`

Authentication:

- HTTP Basic or approved administrator session
- TLS required

Authorization:

- `ROLE_ADMIN`

Path parameters:

- `ownerType`: `LEARNER`, `EXPERT`, `PARTNER`, or `ORGANISATION`
- `ownerId`: existing registration UUID

Request DTO:

```json
{
  "verificationStatus": "APPROVED",
  "canonicalCountryId": "IN",
  "canonicalStateId": "IN-UP",
  "canonicalCityId": "IN-UP-GHAZIABAD",
  "locationType": "CITY",
  "reason": "Canonical location verified against the maintained geography reference."
}
```

Response DTO:

```json
{
  "ownerType": "LEARNER",
  "ownerId": "00000000-0000-0000-0000-000000000001",
  "verificationStatus": "APPROVED",
  "canonicalCountryId": "IN",
  "canonicalStateId": "IN-UP",
  "canonicalCityId": "IN-UP-GHAZIABAD",
  "locationType": "CITY",
  "verifiedAt": "2026-12-15T02:43:07Z",
  "aggregateConsentGranted": false
}
```

Validation:

- Matching registration exists
- Canonical IDs exist
- State belongs to country
- City belongs to state and country
- Location type is compatible
- Rejection requires a reason

This operation does not change aggregate consent or location visibility.

HTTP status:

- `200 OK`
- `400 Bad Request`
- `401 Unauthorized`
- `403 Forbidden`
- `404 Not Found`
- `422 Unprocessable Entity`
- `500 Internal Server Error`

### 6.7 Administrator revoke aggregate consent

`POST /api/v1/admin/map/consents/{ownerType}/{ownerId}/revoke`

Authentication:

- HTTP Basic or approved administrator session
- TLS required

Authorization:

- `ROLE_ADMIN`

Request DTO:

```json
{
  "scope": "AGGREGATE",
  "reason": "Member requested withdrawal.",
  "policyVersion": "hybrid-map-aggregate-v1"
}
```

Response DTO:

```json
{
  "ownerType": "LEARNER",
  "ownerId": "00000000-0000-0000-0000-000000000001",
  "scope": "AGGREGATE",
  "aggregateConsent": false,
  "revokedAt": "2026-12-15T02:43:07Z"
}
```

HTTP status:

- `200 OK`
- `400 Bad Request`
- `401 Unauthorized`
- `403 Forbidden`
- `404 Not Found`
- `500 Internal Server Error`

## 7. Individual Discovery Status

No individual discovery endpoints are Phase 1.

The following must remain unavailable until a future approval:

- `GET /api/v1/map/members`
- `GET /api/v1/map/members/{slug}`
- Any endpoint exposing owner UUIDs, email, phone, exact address, or private coordinates

No future endpoint may be enabled merely because `MapConsent.aggregateConsent=true`.

## 8. Security Model

### 8.1 Existing SecurityConfig review

The existing [SecurityConfig.java](../backend/src/main/java/com/remosens/geospatials/config/SecurityConfig.java) is:

- Stateless
- HTTP Basic
- CSRF disabled
- Public by default outside `/api/v1/admin/**`
- In-memory administrator credentials

It does not provide suitable browser-session CSRF protection or member authentication. It is not sufficient for member `PATCH` operations.

### 8.2 Public endpoints

Public endpoints must:

- Be explicitly match-listed in SecurityConfig
- Use only GET methods
- Return public-safe DTOs
- Use server-side privacy eligibility
- Apply CORS and rate limiting

### 8.3 Administrator writes

The preferred initial implementation is a stateful administrator session:

- Login form or authenticated session
- Spring Security CSRF enabled
- Secure, HTTP-only, SameSite cookies
- HTTPS-only session cookie
- Short session timeout
- `ROLE_ADMIN`
- Administrator-origin and CORS allowlist validation

If HTTP Basic is retained temporarily:

- Enable a custom `X-CSRF-Token` flow for browser administrator writes
- Use a random server-generated CSRF token
- Validate `Origin` and `Referer`
- Require HTTPS
- Restrict CORS credentials and allowed origins
- Do not reuse the password as a CSRF secret
- Do not permit wildcard CORS origins

HTTP Basic alone plus `CSRF.disable()` is not an acceptable browser-admin write design.

### 8.4 Consent-link confirmation

The confirmation endpoint is:

- Public
- Token-authorized
- One-time
- Not owner-ID authorized
- Protected by rate limiting
- Safe against enumeration
- Not permitted to create or modify location visibility

### 8.5 Revocation

Signed revoke links must be:

- Owner-bound internally
- Action-specific
- One-time
- Short-lived
- Revocable
- Audited

No public endpoint may accept an unrestricted owner UUID and change consent.

## 9. Flyway Adoption Strategy

V1 and V2 retain their historical meanings:

- V1 was a Flyway baseline, not a complete historical table migration.
- V2 creates the existing `UserLocation` table.

No historical V1 or V2 script may be overwritten.

### Case 1: Existing database without history and without V2

Startup behavior:

1. Detect no Flyway history.
2. Run Flyway baseline-on-migrate.
3. Baseline the existing schema at V1.
4. Apply V2.

Do not run a fresh-install V1 migration on this database.

### Case 2: Existing database through V2

Startup behavior:

1. Detect history at V1 and V2.
2. Validate the scripts.
3. Apply no migration.
4. Future migrations begin at V3.

### Case 3: Existing database with V2 but no history

Startup behavior:

1. Detect no Flyway history.
2. Baseline the schema at V2.
3. Do not execute V2.
4. Future migrations begin at V3.

The exact baseline version must be chosen by a preflight schema check. Baseline cannot be assumed from an application property alone.

### Case 4: Fresh empty database

Startup behavior:

1. Apply a new real `V1__create_existing_schema.sql`.
2. The migration creates all pre-existing tables:
   - Learner
   - Expert
   - Partner
   - Organisation
   - Gallery
   - Existing application entities
3. Apply `V2__create_user_locations.sql`.
4. Apply future migrations from V3.

The historical V1 baseline record and the fresh-install V1 migration are different adoption artifacts. Their coexistence must be documented clearly.

### Future migrations

After Phase 1:

- V3: consent and audit tables
- V4: consent-link token table and location verification
- V5+: profile or individual discovery only after approval

Future migrations must:

- Never infer aggregate consent
- Never grant individual discovery
- Never publish existing exact coordinates
- Never overwrite canonical geographic verification

### Hibernate transition

Hibernate should remain `ddl-auto=update` until:

- Fresh V1 creates every existing JPA table
- V2/V3 migrations match JPA mappings
- Existing database adoption is verified
- PostgreSQL integration tests pass
- Expression indexes are verified
- No Hibernate-only DDL is required

Then switch to `validate`.

## 10. Phase 1 Implementation Plan

### Backend entities and migrations

- V3 `map_consents`
- V3 `map_consent_audit`
- V3 `consent_link_tokens`
- V3 `location_verifications`
- Canonical geographic reference tables
- City/state/country canonicalization indexes
- Migration adoption documentation

### Repositories

- `MapConsentRepository`
- `MapConsentAuditRepository`
- `ConsentLinkTokenRepository`
- `LocationVerificationRepository`
- Geographic reference repositories
- Aggregate query repository

### Services

- `AggregateMapService`
- `GeographicNormalizationService`
- `MapConsentService`
- `ConsentLinkService`
- `LocationVerificationService`
- `AggregatePrivacyService`
- `AggregateCacheService`
- `EnumerationDetectionService`

No geocoding provider is required for canonical aggregate eligibility.

### Controllers

- `PublicMapController`
- `MapConsentController`
- `AdminMapController`

### Security

- Public aggregate routes
- Protected administrator writes
- Token-only public confirmation
- Explicit CSRF strategy
- CORS allowlist
- Origin validation
- Public rate limiting

### Frontend

- Future `/map` route
- `MapPage`
- Map aggregates fetch service
- Filter controls
- MapLibre aggregate markers
- Loading, empty, and error states
- Map instance cleanup
- Mobile responsiveness
- Existing navigation integration

MapLibre and email dependencies are external Phase 1 dependencies.

The current frontend has no MapLibre dependency and no `/map` route.

### Tests

Automated unit tests:

- Threshold exact boundary
- Count bands
- Role/category suppression
- Complement suppression
- Geographic fallback
- Differencing attacks
- Snapshot consistency
- Consent grant/revoke
- Token expiry
- Token one-time use
- Token action scope
- Policy mismatch
- Owner existence
- Cache invalidation
- Location verification without consent
- Canonical geography rejection
- Private coordinate non-exposure

PostgreSQL integration tests:

- Existing database without history/no V2
- Existing database through V2
- Existing database with V2/no history
- Fresh database
- Migration re-run
- Aggregate SQL
- Consent and revocation
- Constraint enforcement
- Token uniqueness and expiry

Security tests:

- Anonymous public aggregate access
- Anonymous write rejection
- Invalid admin role
- CSRF rejection
- Origin rejection
- Token enumeration protection
- Raw token non-persistence

Frontend tests:

- Filter transitions
- Suppression state
- Empty state
- Loading state
- API error state
- Map cleanup
- Responsive navigation

## 11. Phase 2 and Deferred Features

Phase 2 requires:

- Member authentication
- Individual discovery consent
- Public profile approval
- Opaque public member slugs
- Approved approximate/professional coordinates
- Individual marker and profile endpoints
- Profile rate limits
- Re-identification tests

Phase 2 must not be enabled from aggregate consent.

## 12. External Dependencies

Phase 1 external dependencies:

- PostgreSQL
- Flyway
- Email delivery provider
- MapLibre GL JS
- Map tile provider
- Geographic reference dataset
- TLS/domain infrastructure

Geoapify is not required for the initial aggregate-only release.

Geoapify is deferred until a future member location update or individual coordinate workflow is implemented.

The tile provider may be OpenFreeMap, a self-hosted compatible provider, or an approved commercial provider.

## 13. Outstanding Decisions

The following decisions require explicit approval:

1. Which geographic reference dataset is licensed and used for canonical IDs.
2. Which email provider and verified sender domain are used.
3. Whether administrators use HTTP Basic temporarily or a stateful administrator session.
4. The exact cache backend and cache expiration policy.
5. Whether the 60-second snapshot duration is acceptable for launch.
6. Whether the public response should suppress category breakdowns by default.
7. Whether fresh-install V1 will be a real migration or a generated deployment script.

## 14. Change Report

### What changed

This revision:

- Removed aggregate eligibility’s dependency on public location visibility and individual public coordinates.
- Separated aggregate consent, location visibility, verification, individual discovery, and profile approval.
- Limited Phase 1 consent links to aggregate grant and revoke.
- Added explicit `ConsentLinkToken`, `LocationVerification`, audit, and member revocation responsibilities.
- Added fixed geographic hierarchy and a consistent snapshot algorithm.
- Added complement suppression and overlapping-query differencing safeguards.
- Added exact Phase 1 REST URL, DTO, status, cache, validation, and rate-limit contracts.
- Added the Flyway baseline/adoption matrix for existing and fresh databases.
- Added an explicit HTTP Basic and CSRF risk strategy.
- Added canonical geography and public centroid semantics.
- Added a Phase 1 aggregate-only implementation plan.

### Contradictions resolved

- Aggregates no longer require `visibility=APPROXIMATE/PUBLIC`.
- Location verification no longer grants consent.
- Individual discovery remains unavailable and independent.
- Private exact coordinates are not public aggregation coordinates.
- Count bands and caching are no longer described as complete privacy guarantees.
- Flyway V1 baseline behavior is separated from fresh-install V1 migration behavior.
- Phase 1 is no longer dependent on member authentication or public profile approval.

### Architecture readiness

The architecture is ready for implementation only after the outstanding decisions are approved. No implementation is authorized by this document.

## 15. Canonical Geography Architecture Corrections

The following corrections apply to the canonical geography portion of this specification. They are
architectural recommendations and do not modify source code or the database.

### 15.1 Verified Repository Facts

- **Verified:** Flyway is provided by `flyway-core`, `flyway-database-postgresql`, and
  `spring-boot-flyway`.
- **Verified:** The repository contains no real V1 initial-schema migration.
- **Verified:** V1 is configured as a baseline by default.
- **Verified:** V2 creates `user_locations`.
- **Verified:** V3 creates `map_consents`, `map_consent_audit`,
  `consent_link_tokens`, and `location_verifications`.
- **Verified:** Hibernate remains environment-driven with `ddl-auto=update`.
- **Verified:** [UserLocation.java](../backend/src/main/java/com/remosens/geospatials/entity/UserLocation.java)
  stores private/public coordinates and free-text country/state/city fields.
- **Verified:** [LocationVerification.java](../backend/src/main/java/com/remosens/geospatials/entity/LocationVerification.java)
  stores canonical ID strings but is not currently related to canonical country/state tables.
- **Verified:** [MapConsent.java](../backend/src/main/java/com/remosens/geospatials/entity/MapConsent.java)
  is independent of `LocationVisibility` and public coordinates.
- **Verified:** Fresh and existing migration behavior has not been proven with an initial-schema
  migration for V1 because no such migration exists.

### 15.2 Flyway Compatibility Decision

#### Recommended Strategy: Separate Fresh-Install Bootstrap

**Recommended design**

For fresh databases, use a separate bootstrap process that creates the complete schema for
V1 through the latest approved baseline, then creates a Flyway history declaring V1 as a
baseline and V2/V3 as applied migrations.

The normal application startup must not run V2 or V3 again after the bootstrap process.

Use an explicit bootstrap command or deployment job, not `baseline-on-migrate`, for an
unknown existing database.

#### Why not a real V1 migration

A migration script at V1 would conflict with the meaning of the existing V1 history record.
Existing databases may already contain:

- A V1 baseline record
- V2 tables
- V3 tables
- No complete V1 history

Using a real V1 migration cannot safely replace those states. It could create duplicate
tables or require destructive versioned history manipulation.

#### Database-state procedure

**1. Completely empty PostgreSQL database**

- Run the separate fresh-bootstrap process.
- Create complete pre-existing application tables.
- Apply V2 and V3 schema in the bootstrap process.
- Record Flyway history for baseline V1 and successful V2/V3.
- Run V4 onward normally.

**2. Existing database baselined at V1**

- Do not run bootstrap.
- Validate the V1 baseline.
- Execute V2 only if absent.
- Execute V3 only if absent.

**3. Existing database with V2 applied**

- Do not rerun V2.
- Validate V2 constraints and table shape.
- Apply V3 if absent.
- Record missing history only after schema preflight.

**4. Existing database with V3 applied**

- Do not rerun V2 or V3.
- Validate existing V2/V3 tables.
- Record missing history only after successful preflight.
- Continue with V4 onward.

**5. Existing schema with missing or incomplete Flyway history**

- Stop automatic startup migration.
- Compare tables and constraints against the approved V1/V2/V3 definitions.
- Create a repair plan for the operator.
- Never automatically baseline an unknown schema.

**6. Existing V2 tables with no migration history**

- Preflight V2 before history repair.
- If compatible, baseline V2 as applied.
- Apply V3 only if absent.
- Record history at V2/V3 only after verification.

No data-loss migration or automatic unknown-schema baseline is allowed.

Rollback is forward-fix-oriented: preserve migration history, restore from backup if a
bootstrap fails, and never delete V1/V2/V3 history rows to retry a migration.

Hibernate should remain `update` until a fresh database, existing database, V1 baseline,
V2 migration, V3 migration, and future migrations are all verified.

### 15.3 V4–V7 Dependency Graph

The corrected forward sequence is:

- V4: source releases, countries, states
- V5: external IDs and GeoNames places
- V6: aliases and point provenance
- V7: import staging, issues, candidates and review decisions

V5 may reference V4 countries/states.

V6 may reference V4 geography and V5 places.

V7 may reference V4, V5 and V6 entities only after they exist.

#### V4

Tables:

- `geo_source_releases`
- `geo_countries`
- `geo_states`

Dependencies:

- No backward geographic migration dependency beyond V1/V2/V3.

Indexes:

- ISO alpha-2 unique
- ISO alpha-3
- Country normalized name
- State `(country_id, normalized_name)`
- State external boundary ID
- Source release provider/type/version

Constraints:

- Valid ISO alpha-2 pattern
- Approved country has a display name
- State belongs to exactly one country
- Source release requires checksum, license and attribution fields

Volume:

- Countries: low hundreds
- States: low thousands

Deletion/update behavior:

- Source releases are immutable or append-only
- Retire countries/states instead of hard-delete
- Preserve historical external mappings

#### V5

Tables:

- `geo_country_external_ids`
- `geo_state_external_ids`
- `geo_place_external_ids`
- `geo_places`

Dependencies:

- V4 source releases, countries and states

Indexes:

- GeoNames ID
- Place normalized name
- Place country
- Place state
- External provider and external ID

Constraints:

- Place country foreign key required
- State foreign key optional
- State belongs to the place country
- GeoNames IDs are unique within a source release
- External identifier uniqueness is source-release-specific

Volume:

- GeoNames place records may be large
- Import only approved feature codes for India

Deletion/update behavior:

- Deactivate stale source mappings
- Preserve source record history
- Never overwrite a GeoNames record by display name

#### V6

Tables:

- `geo_country_aliases`
- `geo_state_aliases`
- `geo_place_aliases`
- `geo_country_point_provenance`
- `geo_state_point_provenance`
- `geo_place_point_provenance`

Separate typed tables are preferred over polymorphic aliases or points.

Dependencies:

- V4 countries/states
- V5 places

Indexes:

- Normalized alias
- Alias language
- Parent geography
- Point approval status
- Source release

Constraints:

- Alias references exactly one concrete geography
- Place alias state/country consistency
- Point uses valid CRS and latitude/longitude
- Point source release and source checksum required
- Approved point requires approved-by and approved-at
- Rejected point requires rejection reason
- GeoNames points are not labeled boundary centroids

Volume:

- Countries and states: low volume
- Place aliases: potentially large

#### V7

Tables:

- `geo_import_staging`
- `geo_import_issues`
- `geo_import_candidates`
- `geo_import_reviews`

Dependencies:

- V4 source/geography
- V5 place identities
- V6 aliases/provenance

Table responsibilities:

- Staging preserves raw source attributes and source record identifiers.
- Issues record technical/data-quality failures.
- Candidates record proposed source-to-canonical relationships.
- Reviews record append-only human decisions.

Indexes:

- Source release
- Import batch
- Normalized source name
- Issue status/severity
- Candidate status/confidence
- Review candidate/reviewer timestamp

Constraints:

- Staging source release required
- Issue requires source release and severity
- Candidate resolves to exactly one concrete candidate type
- Review references one candidate
- Approved review requires evidence/reason and reviewer
- Revocation or supersession must be append-only

Volume:

- Staging and issues can be large
- Imports should use archive/retention policies

### 15.4 Polymorphic Integrity Decision

A shared geography supertype is unnecessary for India-first implementation.

Use typed tables and typed foreign keys.

#### External identifiers

- Use `geo_country_external_ids`
- Use `geo_state_external_ids`
- Use `geo_place_external_ids`
- Each table has a direct foreign key to its target table

#### Aliases

- Use `geo_country_aliases`
- Use `geo_state_aliases`
- Use `geo_place_aliases`
- No polymorphic geography UUID aliases

#### Point provenance

- Use `geo_country_point_provenance`
- Use `geo_state_point_provenance`
- Use `geo_place_point_provenance`
- Direct foreign keys provide PostgreSQL referential integrity

#### Import candidates

Use concrete candidate tables or typed candidate foreign-key columns.

Recommended option:

- `geo_import_country_candidates`
- `geo_import_state_candidates`
- `geo_import_place_candidates`

Avoid generic `geography_type/geography_id` candidate columns.

#### Review decisions

Use `candidate_id` as a direct foreign key to a shared immutable candidate base or separate
typed review tables.

The application should not invent a polymorphic UUID reference that PostgreSQL cannot
validate.

Application-only polymorphism is weaker and permits dangling references through SQL, imports,
administrative tools or future migrations.

### 15.5 Import Lifecycle

#### Raw staging

Store:

- Source release
- Source record identifier
- Raw source attributes
- Normalized source attributes
- Import batch
- Processing status
- Imported timestamp

Raw staging records are not public API entities.

#### Import issues

Record:

- Invalid geometry
- Missing source ID
- Duplicate source record
- Unresolvable hierarchy
- Invalid coordinate
- Unsupported feature code
- Severity
- Status
- Resolution
- Resolution timestamp

#### Import candidates

Record proposed relationships:

- Source state to canonical state
- GeoNames place to canonical place
- External identifier to canonical geography

Registration matching is excluded from source-import candidates.

#### Human reviews

Record:

- Candidate
- Decision
- Reviewer
- Timestamp
- Evidence
- Reason
- Previous decision

Review history is append-only.

### 15.6 Projection Decision

#### Recommended Published CRS

Use **EPSG:6933 — WGS 84 / NSIDC EASE-Grid 2.0 Global** for initial country/state
representative-point derivation if human approval confirms it.

Characteristics:

- WGS84 datum
- Lambert cylindrical equal-area projection
- Global equal-area grid framework
- Suitable for India but not a national India-specific projection
- No custom EPSG identifier is required
- The projection parameters are published and reproducible

Limitations:

- It is optimized for global equal-area grids
- It may not be the best national boundary projection for every India state
- Geometry/component handling must be tested for remote territories

#### Alternative

An India-specific Albers equal-area conic with project parameters may be preferred for
country/state representative points. It currently has no verified EPSG identifier and is
not production-approved.

The exact CRS must be approved before implementation.

The CRS definition must be stored as:

- Authority
- EPSG or `CUSTOM` identifier
- Full Well-Known Text or PROJ string
- Area of use
- Datum
- Projection parameters
- Library and library version

#### Geometry method

Use `LARGEST_COMPONENT_INTERIOR_POINT_V1`.

Process:

1. Validate GeoJSON structure.
2. Verify CRS84/WGS84 longitude/latitude coordinate authority.
3. Validate longitude/latitude bounds.
4. Validate ring closure.
5. Use JTS or an equivalent library to validate geometry.
6. Repair invalid geometry only when an explicit repair policy is logged.
7. Select the largest polygon component.
8. Transform to EPSG:6933 or the approved CRS.
9. Generate an interior representative point.
10. Transform back to WGS84/EPSG:4326.
11. Verify containment in the original component.
12. Round only after containment validation.
13. Preserve a geometry checksum and the library version.

Multipart, antimeridian and very distant union-territory components require component-level
validation. The point must be reviewed if no suitable component exists.

This is a representative point, not a geometric centroid.

### 15.7 Consent and Location Separation

The existing relationship remains:

- Canonical geography: identity and country/state reference only
- Location verification: administrator-controlled verification status
- Aggregate consent: separate explicit consent
- Location visibility: separate location publication preference
- Individual discovery: outside Phase 1
- Professional-location consent: separate future consent

Future canonical geography should therefore:

- Add canonical country/state foreign-key IDs to a future location verification mapping
- Never grant aggregate consent
- Never set `LocationVisibility`
- Never expose private coordinates
- Never require public coordinates for aggregate eligibility
- Never enable city aggregate markers
- Leave existing registrations unconsented
- Keep professional-location publication separate

No existing entity behavior should be changed during canonical geography implementation.

### 15.8 Licensing and Attribution

#### geoBoundaries

Preserve:

- Snapshot `1c423398df24ddf6e730b116567d2181c9782778d0459c3f3b76ca2f9f12b6bc`
- Collection `gbOpen`
- India ADM0/ADM1 metadata
- Artifact URLs
- SHA-256 checksums
- Boundary IDs
- Reference year
- Source update date
- License identifier
- License URL
- Attribution text

Human/legal approval of CC BY 2.5 India remains required.

This source is not production-licensed until that decision is recorded.

#### GeoNames

Preserve:

- India dump URL
- Download version or modified date
- `geonameid`
- Alternate-name data
- CC BY 4.0 license reference
- Attribution text
- Source update/deletion provenance

GeoNames coordinates must never be imported as centroids or public aggregate points.

### 15.9 India-Only Launch Decision

**Recommended design:** India-only initial launch.

The schema will remain multi-country:

- Country uses ISO alpha-2 and an internal UUID
- State uses a country foreign key
- Place uses country/state foreign keys
- Source releases are country-specific
- External IDs are provider/source-specific

Country expansion requires data and migration, but no schema redesign.

Public filters should accept:

- Only active, approved imported countries
- No arbitrary unsupported country

Unsupported countries should return an empty option set or a documented `400/404` validation
response rather than infer global coverage.

India-only launch remains a human approval decision until explicitly recorded.

### 15.10 Exact Implementation Sequence

Future implementation should proceed independently and in reviewable increments:

1. Flyway bootstrap/adoption implementation and tests.
2. Canonical country/state V4 migration.
3. GeoNames place/alias V5 migration.
4. Source/external-ID/provenance V6 migration.
5. Import staging/review V7 migration.
6. Controlled source import and checksum validation.
7. Equal-area CRS approval and representative-point derivation.
8. Read-only registration coverage audit.
9. Read-only registration-to-geography candidate matching.
10. Aggregate API implementation only after privacy and migration review.

No implementation has started.

**Status: ARCHITECTURE CORRECTIONS COMPLETE — IMPLEMENTATION NOT STARTED**
