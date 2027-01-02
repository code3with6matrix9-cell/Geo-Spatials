# Geo-Spatials Frontend

React + Vite frontend. The Gallery reads files from the Geo-Spatials Spring Boot API on the VPS. This frontend does not connect to Supabase.

## Local development

1. Run the backend on `http://localhost:8080` and configure a local PostgreSQL database.
2. Optionally create `frontend/.env` from `frontend/.env.example` to override the Vite defaults. `.env` is gitignored; never commit real credentials.
3. Run:

```bash
npm ci
npm run dev
```

The frontend defaults to `http://localhost:8080` for local API calls. The `/map` Google Maps discovery page requires a browser-visible Google Maps JavaScript API key in `VITE_GOOGLE_MAPS_API_KEY` (see `frontend/.env.example`); when it is missing, the map shows a configuration error instead of crashing. See the [Configuration Guide](../docs/CONFIGURATION.md) and [V2 Public Discovery Map](../docs/V2_PUBLIC_MAP.md) for development, Google Cloud key restrictions, privacy, and production settings.

## Production build

Dokploy builds this directory using `Dockerfile`. Set the build argument `VITE_API_BASE_URL` to the public backend origin and `VITE_GOOGLE_MAPS_API_KEY` to the restricted browser key for Maps JavaScript API. Vite embeds these values into the compiled frontend at build time, so changing either requires a rebuild. Restrict the key in Google Cloud by HTTP referrer and API scope; it is intentionally never read by the backend.

## Gallery and admin uploads

- Public Gallery: `/gallery` and `/gallery/:eventSlug`.
- Admin upload page: `/admin/upload`.
- Admin uploads use a browser session cookie plus CSRF protection: the page calls `/api/v1/admin/session/csrf` before `/api/v1/admin/session/login`, sends the rotated CSRF header on uploads, syncs, and logout. The password is kept in React state only, cleared after login, and is not saved in `localStorage` or `sessionStorage`; the CSRF token is held in memory.
- Image files uploaded to the Gallery are public. Documents are stored privately and are not returned as downloadable public URLs.

## Contrast repair utility

`src/lib/contrastRepair.js` exports `getContrastRatio` and `repairContrastPair` for 3- or 6-digit hex color pairs. The repair searches foreground and background HSL lightness changes, chooses the smallest adjustment that meets the requested ratio, and preserves the text/surface luminance ordering. It is a reusable utility; it does not automatically rewrite the site's CSS or replace a full accessibility audit.

## Documentation

See the [Hybrid Community Map implementation record](../docs/HYBRID_COMMUNITY_MAP_IMPLEMENTATION.md) (especially Section 13, Deployment Notes) and the repository root README for deployment guidance. There is no standalone `DEPLOYMENT_GUIDE.md` in this repository.
