# Geo-Spatials Frontend

React + Vite frontend. The Gallery reads files from the Geo-Spatials Spring Boot API on the VPS. This frontend does not connect to Supabase.

## Local development

1. Run the backend on `http://localhost:8080` and configure a local PostgreSQL database.
2. Create `frontend/.env` from `.env.example`.
3. Run:

```bash
npm ci
npm run dev
```

The frontend defaults to `http://localhost:8080` for local API calls.

## Production build

Dokploy builds this directory using `Dockerfile`. Set the build argument `VITE_API_BASE_URL` to the public backend origin, for example `https://api.geospatials.org`. Vite embeds this URL into the compiled frontend at build time; changing it requires a rebuild.

## Gallery and admin uploads

- Public Gallery: `/gallery` and `/gallery/:eventSlug`.
- Admin upload page: `/admin/upload`.
- Admin upload requests use HTTP Basic authentication against the backend. The page does not save the admin password in localStorage or sessionStorage.
- Image files uploaded to the Gallery are public. Documents are stored privately and are not returned as downloadable public URLs.

See the repository root `DEPLOYMENT_GUIDE.md` for the complete VPS/Dokploy procedure.
