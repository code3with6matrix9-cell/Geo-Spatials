# Geo-Spatials

This repository is updated for deployment on a Hostinger VPS with Dokploy. The Gallery uses Spring Boot APIs and a persistent VPS filesystem directory; it no longer calls Supabase Storage.

Read [`DEPLOYMENT_GUIDE.md`](./DEPLOYMENT_GUIDE.md) before deploying. It includes the Dokploy service setup, SFTP/FileZilla directory layout, PostgreSQL configuration, environment variables, domain setup, API checks and website verification.

## Services

- `frontend/`: React + Vite + Nginx.
- `backend/`: Spring Boot Java 21 API, HTTP Basic administrator endpoints, PostgreSQL file metadata and VPS file storage.
- PostgreSQL: create as a separate database service in the same Dokploy project.

## Important

Set the real `DB_PASSWORD`, `ADMIN_PASSWORD`, `DB_URL` and other deployment values in Dokploy, not in Git. Create the VPS bind-mount directory `/var/lib/geospatials/uploads` and mount it to `/app/uploads` in the backend application.
