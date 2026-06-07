# Capstone 2 — Authentication, Roles, and Organization Isolation

## Capstone

Capstone 2: Authentication, Roles, and Organization Isolation. Build the first
application slice on top of the Capstone 1 foundation — sign-in, JWT-backed
sessions, role-based authorization, and same-organization access control — so
later capstones (tickets, SLA, reports) have an authenticated, tenant-aware base.

## Date

2026-06-07

## Scope

Authentication and authorization only. This capstone delivers JWT login, the
`me` endpoint, a role-scoped organization roster endpoint, seeded demo accounts,
and the frontend auth provider / protected routes. Tickets, the SLA engine,
internal notes vs. client-visible comments, and reports are explicitly **out of
scope** and are **not** built here. Public self-registration, refresh tokens, and
Testcontainers integration tests are also not implemented.

## Role Work Completed

### Backend/Data Owner

- Added the `users` domain (`UserAccount`, `UserAccountRepository`, `UserRole`,
  `UserStatus`) and the `organizations` domain (`Organization`,
  `OrganizationRepository`, `OrganizationStatus`) on the V1 schema.
- Authored Flyway migration `V2__seed_demo_accounts.sql` seeding three
  organizations (ClientFlow Platform, Acme Consulting, Globex Support) and their
  users with deterministic UUIDs and a shared `Password123!` bcrypt password
  (pgcrypto). The migration is idempotent via `ON CONFLICT DO NOTHING`.

### Backend Auth/Security Owner

- Built the JWT auth stack: `AuthController` (`POST /api/auth/login`,
  `GET /api/auth/me`), `AuthService` (bcrypt verification, opaque 401s),
  `JwtTokenService`/`JwtProperties` (signing, default 3600s expiry), and the
  `LoginRequest`/`LoginResponse`/`AuthUserProfile`/`AuthenticatedUser` DTOs.
- Wired the stateless security filter chain (`SecurityConfig`,
  `JwtAuthenticationFilter`) — public login/health/(local) docs paths, all else
  authenticated — and `RestSecurityErrorHandler` for consistent `401`/`403` JSON.
- Implemented `OrganizationUsersController`
  (`GET /api/organizations/{organizationId}/users`) enforcing organization
  isolation: `PLATFORM_ADMIN` any org, `COMPANY_MANAGER`/`STAFF` own org only,
  `CLIENT_USER` forbidden.

### Frontend Auth Owner

- Built the auth provider (`AuthContext`) with login/logout, localStorage
  session mirroring, and on-mount token re-validation against `GET /api/auth/me`.
- Added `ProtectedRoute` (spinner while restoring, redirect to `/login`, role
  gating), the `/login` page with demo-account quick-fill, the `/dashboard`
  page, and the `/organization/users` roster page, plus `roles.ts` helpers.
- Extended `apiClient` with `login`, `getMe`, and `getOrganizationUsers`, wiring
  the routes through `App.tsx`.

### Product/Docs Owner

- Updated `README.md` (current status, demo-account table, login/dashboard quick
  start), `docs/api.md` (Capstone 2 endpoints, auth model, 401/403 behavior),
  `docs/architecture.md` (auth/security, seed accounts, frontend auth), and
  `incomplete.md` (Capstone 1 + 2 complete; later capstones unfinished).
- Authored this capstone log.

## Verification Summary

After the implementation passes, independent verification subagents reviewed the
backend, frontend, and product/docs work without implementing new feature work.

- **Backend verifier** — reviewed the auth stack, security configuration, and
  organization-isolation rules and ran the backend test suite. **Found no
  required fixes.**
- **Frontend verifier** — reviewed the auth provider and protected routes and
  identified a **race condition**: an in-flight `GET /api/auth/me` token-restore
  could overwrite or clear a session that a concurrent login/logout had already
  changed. **Fix iteration 2** resolved it by guarding the restore result with a
  staleness check (`isStale()` — the request is discarded if the component
  unmounted or the stored token changed while the call was in flight). The fix
  was re-verified and the frontend tests passed.
- **Product/Docs verifier** — reviewed the documentation set for accuracy
  against the implemented Capstone 2 work: `README.md`, `docs/api.md`,
  `docs/architecture.md`, `docs/local-setup.md`, `incomplete.md`, this capstone
  log, and `BUILDING_PLAN.md`. It **found required docs issues** — chiefly copy
  that presented future product goals (ticket workflows, SLA, comments,
  attachments, reports, audit logs, Testcontainers) and not-yet-current services
  (Redis, Mailpit, file storage) as already built, stale `CLIENT` role naming,
  and a `BUILDING_PLAN.md` status/milestone section that did not yet reflect
  Capstone 2 as implemented. **Product/Docs fix iteration 1** addressed these by
  reframing the README summary around current Capstone 2 scope, updating the
  `BUILDING_PLAN.md` Section 3 status and Milestone 2 tasks, marking the
  resume/repo-description copy as final-state template, correcting role naming to
  `CLIENT_USER`, and clarifying that the current Compose stack is
  postgres/backend/frontend (Redis/Mailpit/file storage future-optional).
  **Product/Docs fix iteration 3** then closed the last remaining gap: the
  `# Resume Positioning` section in
  `docs/ClientFlow_Build_Distribution_Workflow.md` was still unqualified, so its
  title, stack, and bullets read as if the full ClientFlow scope were already
  built. A final-state-template disclaimer was inserted immediately under the
  heading, stating the copy describes the complete project once every milestone
  ships — not current status — and that as of Capstone 2 only the foundation plus
  JWT auth, role-based authorization, and organization isolation are implemented;
  ticket lifecycle, internal notes/client comments, SLA tracking, weekly client
  reports, audit logging, dashboard summary APIs, notification job design, and
  JUnit/Testcontainers integration tests are not built yet.

## Test Results

- **Backend `mvn test` — passed (10 tests).** Run on a JDK 21 toolchain.
- **Frontend `npm test` — passed (4 files, 11 tests).**
- **Frontend `npm run build` — passed.**

## Fix Iterations

| Area | Finding | Resolution |
| --- | --- | --- |
| Backend | None — verifier found no required fixes | n/a |
| Frontend | Token-restore race could clobber a concurrent login/logout | Fix iteration 2 added a staleness guard to the `/api/auth/me` restore; re-verified, tests pass |
| Product/Docs | Docs overstated future product goals/services as built, used stale `CLIENT` naming, and `BUILDING_PLAN.md` status/milestones lagged Capstone 2 | Product/Docs fix iteration 1 reworded the README summary, updated `BUILDING_PLAN.md` Section 3 + Milestone 2, marked resume/repo copy as final-state template, fixed role naming to `CLIENT_USER`, and clarified the current Compose services |
| Product/Docs | `BUILDING_PLAN.md` still had stale wording: the Section 13 MVP-level checklists showed completed Capstone 1/2 work as unchecked, and the Section 6 tech-stack note said JWT auth was future | Product/Docs fix iteration 2 checked the completed foundation/auth items in the MVP levels (tickets, comments, SLA, reports, Testcontainers, deployment kept unchecked) and reworded the tech-stack note to state JWT auth ships in Capstone 2, with Testcontainers/advanced work remaining future |
| Product/Docs | `docs/ClientFlow_Build_Distribution_Workflow.md` had an unqualified `# Resume Positioning` section whose title, stack, and bullets presented the full ClientFlow scope (ticket lifecycle, internal notes/client comments, SLA tracking, weekly client reports, audit logging, dashboard summary APIs, notification job design, JUnit/Testcontainers tests) as already complete | Product/Docs fix iteration 3 inserted a final-state-template disclaimer immediately under the `# Resume Positioning` heading clarifying the copy describes the full scope once every milestone is built — not current status — and that as of Capstone 2 only the foundation plus JWT auth, role-based authorization, and organization isolation are implemented, with the remaining features not built yet |

## Done Criteria Status

| Item | Status |
| --- | --- |
| JWT login + `me` endpoints | Done |
| Stateless security filter chain + consistent `401`/`403` JSON | Done |
| Roles + organization-isolation roster endpoint | Done |
| Seed demo accounts (Flyway `V2`) | Done |
| Frontend auth provider, `/login`, protected routes, role gating | Done |
| Backend tests pass (10) | Done |
| Frontend tests (4 files, 11) and build pass | Done |
| Independent verification (backend, frontend, product/docs) complete | Done |
| Documentation updated | Done |

## Not Built In This Capstone

No tickets, SLA engine, internal/client comments, or reports were built — those
remain out of scope. Public self-registration, refresh tokens, and Testcontainers
integration tests are also not implemented.

## Next Capstone

Capstone 3 builds the next application slice on the authenticated, tenant-aware
base established here.
