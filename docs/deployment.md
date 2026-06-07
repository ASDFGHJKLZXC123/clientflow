# Deployment

## Live Cloud Deployment

**Live cloud deployment is not implemented.** This project runs locally via
Docker Compose only. No production host, domain, TLS certificate, managed
database, or secrets manager is configured. Deployment to a cloud provider is
planned for future work.

---

## Local Docker Compose Deployment

The full stack (PostgreSQL, Spring Boot backend, React/Vite frontend) runs with:

```bash
cp .env.example .env
docker compose up --build
```

Services:
- PostgreSQL on host port defined by `POSTGRES_HOST_PORT` (default `5432`)
- Backend at `http://localhost:8080`
- Frontend at `http://localhost:5173` (proxies `/api` to the backend)

See [docs/local-setup.md](local-setup.md) for the step-by-step local guide.

---

## Environment Variables

The following variables are read from `.env` (or the host environment) by
`docker-compose.yml`. The defaults in `.env.example` are suitable for local
development only -- do not use them in production.

| Variable | Purpose | Default (dev only) |
|---|---|---|
| `POSTGRES_DB` | Database name | `clientflow` |
| `POSTGRES_USER` | Database user | `clientflow` |
| `POSTGRES_PASSWORD` | Database password | `clientflow_dev_password` |
| `POSTGRES_HOST_PORT` | Host port for Postgres | `5432` |
| `CLIENTFLOW_JWT_SECRET` | HMAC secret for signing JWTs | (weak dev value) |
| `CLIENTFLOW_JWT_EXPIRATION_SECONDS` | Token lifetime in seconds | `3600` |

In production every secret-bearing variable (`POSTGRES_PASSWORD`, `CLIENTFLOW_JWT_SECRET`)
must come from a secrets manager or injected environment -- never committed to
source control.

---

## Production Split Notes

A typical production topology for this stack would separate the three tiers:

- **Static frontend** -- build with `npm run build` (outputs to `dist/`), then
  serve from a CDN or static hosting service (S3 + CloudFront, Netlify, etc.).
  The Vite build produces a single-page application.
- **Spring Boot backend** -- run as a container or on a VM/PaaS behind a
  reverse proxy (e.g. nginx or an ALB). Expose only the `/api` path publicly.
- **PostgreSQL** -- use a managed database service (RDS, Cloud SQL, etc.) rather
  than a container in production.

### SPA Rewrite Note

Because the frontend is a single-page application, any HTTP server or CDN
serving the static files must rewrite all non-asset paths to `index.html` so
that React Router can handle client-side routing. Without this rewrite, direct
navigation to paths such as `/dashboard` or `/tickets/123` returns a 404 from
the file server.

Example nginx config fragment:

```nginx
location / {
    try_files $uri $uri/ /index.html;
}
```

---

## Secrets and Configuration Checklist

Before deploying to any non-local environment, verify:

- [ ] `CLIENTFLOW_JWT_SECRET` is a cryptographically random value of at least 32 bytes,
  stored in a secrets manager -- not in `.env` or source control.
- [ ] `POSTGRES_PASSWORD` is a strong random password stored in a secrets
  manager.
- [ ] `POSTGRES_USER` and `POSTGRES_DB` are set to production values.
- [ ] `CLIENTFLOW_JWT_EXPIRATION_SECONDS` is reviewed for your session length policy.
- [ ] The backend `application.yml` `spring.datasource.url` points to the
  production database host (via environment variable override).
- [ ] CORS origins in `SecurityConfig` are locked to the production frontend
  domain, not a wildcard.
- [ ] The Flyway V2 seed migration (`V2__seed_demo_accounts.sql`) is not applied
  in production, or the demo accounts are removed/disabled after migration.

---

## Production Hardening Checklist

Items not yet implemented but required before a real production deployment:

- [ ] TLS termination (HTTPS) -- at the load balancer or reverse proxy layer.
- [ ] Rotate JWT secret without downtime (refresh token support is not yet
  implemented).
- [ ] Real email delivery -- SMTP or a transactional email provider (currently
  simulated by `NotificationWorker` marking jobs SENT with no actual send).
- [ ] Binary file storage -- an object store (S3-compatible) for attachments;
  currently only metadata is stored.
- [ ] Audit log -- record who changed what and when for compliance.
- [ ] Rate limiting and brute-force protection on `POST /api/auth/login`.
- [ ] Health check and liveness/readiness probe configuration for the container
  orchestrator.
- [ ] Database connection pool sizing tuned for production load.
- [ ] Structured logging and log aggregation (e.g. JSON logs shipped to a log
  management service).
- [ ] Monitoring and alerting on error rates and SLA breach events.
