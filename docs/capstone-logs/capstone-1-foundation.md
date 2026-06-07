# Capstone 1 — Foundation

## Capstone

Capstone 1: Foundation. Stand up the baseline project skeleton across backend, frontend, and DevOps so later capstones have a working, runnable base to build on.

## Date

2026-06-06

## Scope

Foundation only. This capstone establishes the runnable skeleton: a Spring Boot backend with a health endpoint and the initial database schema, a Vite/MUI frontend shell, the Docker/CI/local-setup plumbing, and the supporting documentation. Application features (authentication, ticket workflows, SLA logic, reporting) are explicitly out of scope for this capstone and are **not** built here — only the database tables and project scaffolding that future capstones will build on.

## Role Work Completed

### Backend Owner

- Established the Spring Boot backend foundation (project skeleton, build, application wiring).
- Added a health endpoint for liveness/readiness checks.
- Added Flyway-managed schema migration creating the `organizations`, `users`, and `tickets` tables.
- Modeled tenancy with same-org composite foreign keys so child rows must reference a parent within the same organization.

> Note: the `tickets` table is schema scaffolding only. No ticket, auth, SLA, or reporting behavior is implemented in this capstone.

### Frontend Owner

- Built the Vite + MUI frontend shell.
- Added the `/` and `/status` routes/pages.
- Added an API client for talking to the backend.
- Added frontend tests for the shell.

### Testing/DevOps Owner

- Authored the Docker Compose stack with `postgres`, `backend`, and `frontend` services.
- Added Dockerfiles for the backend and frontend.
- Added CI configuration.
- Added environment example files and a `.dockerignore`.
- Wrote the local setup documentation.

### Product/Docs Owner

- Created this capstone log.
- Owns keeping the project documentation accurate and in sync with the delivered foundation.

## Verification Summary

An independent verification pass reviewed the foundation work across all roles via static and source inspection. The review surfaced a set of correctness, documentation, and configuration issues, all of which were addressed in the fix iterations below. No application-level features were verified or claimed, because none are in scope for this capstone.

## Fix Iterations

Issues found during verification and the fixes applied:

**Backend**
- Same-org composite foreign keys corrected so child rows are constrained to the parent's organization.
- Documented the `pgcrypto` extension requirement.
- Prevented Swagger/OpenAPI UI from being exposed in production.
- Hardened the database password handling.

**Frontend**
- Fixed environment loading via `loadEnv`.
- Fixed the build script.
- Documented the SPA fallback (history-API routing) requirement.
- Adjusted the shell for mobile.
- Added Vite environment type definitions.
- Upgraded the Vite/Vitest toolchain and corrected the Node engine constraint and docs, clearing all `npm audit` findings (0 vulnerabilities at `--audit-level=low`).

**DevOps**
- Updated the frontend Dockerfile to install from the committed `package-lock.json` via `npm ci` for reproducible, deterministic builds.
- Fixed `.env` interpolation in Compose.
- Corrected the `.dockerignore`.
- Corrected the Postgres host port mapping.

## Runtime Verification

Runtime checks were executed end-to-end across the backend, frontend, and the full Docker Compose stack:

- **Backend tests passed:** the backend test suite ran and passed on a JDK 21 toolchain.
- **Frontend dependencies installed:** dependencies were installed and `package-lock.json` was created.
- **Frontend tests passed:** `npm test` passed (1 file, 2 tests).
- **Frontend build passed:** `npm run build` passed.
- **Frontend dependency audit clean:** `npm audit --audit-level=low` passed with 0 vulnerabilities after the Vite/Vitest toolchain upgrade and the Node engine/docs fix.
- **Compose config valid:** `docker compose config` passed, including the `POSTGRES_HOST_PORT` override.
- **Docker base images pulled:** the `maven:3.9-eclipse-temurin-21` and `node:20.19-alpine` base images were pulled successfully.
- **Full Compose build and bring-up passed:** `docker compose build` and `up` completed successfully. The stack was brought up with `POSTGRES_HOST_PORT=55432` because host port `5432` was already occupied.
- **Backend health endpoint reachable:** `GET /api/health` returned `200` with a JSON body.
- **Frontend routes reachable:** `GET /` and `GET /status` each returned `200`.
- **Vite proxy verified:** the Vite dev proxy forwarded `/api/health` to the backend and returned `200`.
- **Database schema verified:** the Postgres database contained the Flyway-managed tables `flyway_schema_history`, `organizations`, `users`, and `tickets`.

## Known Environment Limitations

- **Host port conflict worked around:** host port `5432` was already occupied, so the stack was brought up with `POSTGRES_HOST_PORT=55432`. This is an environment-specific override, not a code change.

The earlier blockers (backend tests requiring a JDK 21 toolchain and the full Compose bring-up requiring the base images to be pulled) have been resolved — both now pass, as recorded in the Runtime Verification section above.

## Done Criteria Status

| Item | Status |
| --- | --- |
| Backend skeleton + health endpoint | Done (backend tests pass on JDK 21; `/api/health` returned 200 JSON) |
| Flyway `organizations`/`users`/`tickets` schema with same-org composite FKs | Done (`flyway_schema_history`, `organizations`, `users`, `tickets` verified in Postgres) |
| Frontend Vite/MUI shell with `/` and `/status`, API client, tests | Done (tests and build pass; audit clean; `/` and `/status` returned 200; Vite proxy `/api/health` returned 200) |
| DevOps: Compose, Dockerfiles, CI, env examples, `.dockerignore`, local setup docs | Done (base images pulled; full `docker compose build`/`up` passed with `POSTGRES_HOST_PORT=55432`) |
| Documentation (this log + accuracy upkeep) | Done |
| Verification issues addressed | Done |

Foundation is delivered and confirmed end-to-end. Backend tests pass on a JDK 21 toolchain, frontend tests/build/audit pass, and the full Docker Compose stack builds and runs — with the backend health endpoint, frontend routes, Vite proxy, and the Flyway-managed schema all verified at runtime.

> Not built in this capstone: authentication, ticket workflows, SLA logic, and reporting.

## Next Capstone

Capstone 2 will build the first application features on top of this foundation. The skeleton has been confirmed to run end-to-end (backend tests on a JDK 21 toolchain and a full `docker compose build`/`up`), so that work can build directly on a verified base.
