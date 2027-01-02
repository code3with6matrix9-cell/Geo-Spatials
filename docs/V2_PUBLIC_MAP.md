# V2 Public Discovery Map

The `/map` route is a Google Maps JavaScript API discovery experience for
verified V2 profiles that have explicitly opted in to a public approximate
location. It replaces the previous MapLibre aggregate-only `/map` page. Legacy
`/api/v1/map/**` aggregate endpoints and their historical design records remain
in the repository for compatibility, but the user-facing map no longer calls
them.

## Privacy and eligibility

A profile is returned by the V2 public map endpoints only when **all** of the
following are true:

- the linked V2 account's email is verified;
- the V2 profile is completed;
- the owner enabled the separate `mapVisible` profile setting (default:
  `false`);
- the backend resolved and persisted a valid approximate public coordinate
  pair from canonical geography data.

`mapVisible` is independent of `consentToContact` and `notifyOnLaunch`. Enabling
contact consent or launch notifications does not make a profile visible on the
map, and enabling map visibility does not grant contact consent.

Approximate coordinates are derived at profile-save time from the canonical
`geo_state_points` and `geo_country_points` representative points:

- If a state/UT is supplied, it is matched within the selected country by
  normalized name or code and the verified state representative point is used.
- If no state is supplied, the verified country representative point is used.
- If the country is unknown/inactive, a supplied state cannot be matched, or no
  verified representative point exists, the public coordinates are cleared and
  the profile stays hidden. No city centroid is invented.
- Private captured `latitude`/`longitude` values are never used for public map
  output.

The public response contains only: opaque `publicId` (never the internal user or
profile UUID), display name, account type, approximate latitude/longitude,
country/state/city labels, account-appropriate designation, organisation name,
description, and technologies. Email, mobile number, password, sessions, OTP
data, exact location, address, URLs, contact consent, and private profile fields
are never returned.

Changing a profile's `mapVisible` value or profile data happens through the
existing authenticated, CSRF-protected profile endpoint (`GET/PUT
/api/v2/profile/me`). No separate public-map authentication mechanism exists.

## Public API

All endpoints are read-only `GET` requests returning the standard `ApiResponse`
envelope. `POST`, `PUT`, `PATCH`, `DELETE`, and any other `/api/v2/map/**` paths
are denied by security rules.

### `GET /api/v2/map/users`

Returns bounded, paginated eligible profiles.

| Query parameter | Rules |
|---|---|
| `accountType` | Optional; one of `LEARNER`, `TRAINER`, `PARTNER`, `ACADEMIA`. |
| `country` | Optional; trimmed string, max 80 characters; case-insensitive match. |
| `state` | Optional; trimmed string, max 80 characters; case-insensitive match. |
| `city` | Optional; trimmed string, max 80 characters; case-insensitive match. |
| `technology` | Optional; one of `GIS`, `REMOTE_SENSING`, `DRONE_UAV`, `PHOTOGRAMMETRY`, `LIDAR`, `SURVEYING_GNSS`, `GEOAI`, `WEB_GIS`, `DIGITAL_TWINS`. |
| `search` | Optional; trimmed text, max 100 characters; case-insensitive substring match over public-facing name, organisation/institution, designation, description, and bio fields. |
| `page` | Optional zero-based page; default `0`; max `100`. |
| `size` | Optional page size; default `20`; minimum `1`, maximum `100`. |

Invalid parameters return HTTP `400`. Filters combine with AND semantics.
Response data shape (field values are illustrative, not a coordinate dataset):

```json
{
  "success": true,
  "message": "Map users retrieved successfully",
  "data": {
    "users": [
      {
        "publicId": "00000000-0000-0000-0000-000000000000",
        "displayName": "Asha Rao",
        "accountType": "TRAINER",
        "approximateLatitude": 18.969,
        "approximateLongitude": 72.821,
        "country": "India",
        "state": "Maharashtra",
        "city": "Pune",
        "designation": "Senior Trainer",
        "organisationName": "Geo Org",
        "description": "Teaches remote sensing.",
        "technologies": ["GIS", "REMOTE_SENSING"]
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "hasMore": false
  }
}
```

### `GET /api/v2/map/filters`

Returns filter options derived only from currently eligible profiles:
`accountTypes`, `countries`, `states` (`{country, state}`), `cities`
(`{country, state, city}`), and `technologies`.

### `GET /api/v2/map/users/{publicId}`

Returns one eligible public profile by its opaque UUID `publicId`. Invalid
UUIDs return `400`; unknown, hidden, incomplete, unverified, or
unlocated profiles return `404`.

The existing in-memory public-map rate limiter also applies to these V2 public
map GET endpoints.

## Frontend configuration

The frontend uses Google Maps Platform exclusively through
`@vis.gl/react-google-maps` and `@googlemaps/markerclusterer`. The key is read
only in `frontend/src/config/googleMaps.js` from:

```text
VITE_GOOGLE_MAPS_API_KEY
```

The key is a browser-visible Google Maps JavaScript API key embedded in the
compiled frontend at build time. It is never read from or sent to the backend.
Set it in local `frontend/.env` (gitignored) or as the `frontend/Dockerfile`
build argument `VITE_GOOGLE_MAPS_API_KEY`:

```bash
cd frontend
cp .env.example .env
# Edit frontend/.env and set VITE_GOOGLE_MAPS_API_KEY
npm ci
npm run dev
```

When the key is missing or blank, the map area displays a clear configuration
error with the variable name instead of crashing. If Google rejects the key or
fails to initialize, the UI shows an unavailable state with remediation
guidance.

### Google Cloud setup checklist

1. Enable **Maps JavaScript API** on the Google Cloud project and attach a
   billing account as required by Google Maps Platform.
2. Create a browser key restricted to the **Maps JavaScript API** only.
3. Add **HTTP referrer** restrictions for the exact deployed and local frontend
   origins (for example `https://your-domain.example/*` and
   `http://localhost:5173/*`).
4. Set quota/alerts appropriate to expected traffic. Do not reuse unrelated
   server or backend keys.
5. Never commit a real key to Git or place it in backend environment variables.
   Changing the key requires rebuilding the frontend because Vite embeds it at
   build time.

## Map UX

- Interactive pan/zoom with custom zoom in/out, reset, and fullscreen controls.
- Marker clustering with distinct account-type marker styles and a marker click
  card showing only privacy-safe public fields.
- Combined filters, search, clear-all, matching profile count, bounded
  pagination, refresh, and loading/error/empty states.
- Responsive filter drawer on small screens.
- Current-location centering uses `navigator.geolocation.getCurrentPosition`
  only after an explicit user click. It never calls `watchPosition`, never
  saves the position, and never sends it to the server.

## Schema and tests

Flyway migration
`backend/src/main/resources/db/migration/V10__add_v2_public_map_visibility.sql`
is additive and adds `map_visible`, opaque `public_id`, public coordinate/level/
resolved-at columns, constraints, and partial indexes to `user_profiles` (plus
supporting indexes on `users` and `user_profile_technologies`). Existing
migrations and legacy tables are untouched.

Tests cover profile visibility lifecycle and coordinate derivation,
eligibility/privacy, filter validation, pagination bounds, security/CSRF
behavior, rate limiting, frontend map service and map components (Google Maps
key/init/error handling, markers/clustering, filters, search, visibility, and
explicit-only geolocation), and V9/V10 PostgreSQL migration behavior.
Testcontainers migration tests run only when Docker is available; local unit
tests mock Google Maps.
