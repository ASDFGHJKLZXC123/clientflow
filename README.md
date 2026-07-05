# ClientFlow

ClientFlow is a client operations portal being built in capstones. **The current
build (Capstone 9) delivers Testing/CI/Deployment/Final Polish** on top of the
Capstone 8 Notifications and File Attachment Metadata, Capstone 7 Weekly Client
Report Generator, Capstone 6 Dashboard and Workload View, Capstone 5 SLA tracking
layer, Capstone 4 comments layer, Capstone 3 ticket workflow, Capstone 2
auth/roles layer, and the Capstone 1 foundation (Spring Boot backend, React/Vite
frontend, PostgreSQL, Docker Compose, CI).

The full build plan is in [BUILDING_PLAN.md](BUILDING_PLAN.md).

## Current Status

**Capstone 9 — Testing/CI/Deployment/Final Polish is implemented**, on top of
the Capstone 8 Notifications and File Attachment Metadata, the Capstone 7 Weekly
Client Report Generator, the Capstone 6 Dashboard and Workload View, the Capstone
5 SLA tracking layer, the Capstone 4 comments layer, the Capstone 3 ticket
workflow, and the Capstone 2 authentication and roles layer.

Implemented so far:

- **Backend auth** — `POST /api/auth/login` (JWT) and `GET /api/auth/me`, a
  stateless JWT security filter, and a role-scoped org roster endpoint
  `GET /api/organizations/{organizationId}/users`. Seed demo accounts ship via a
  Flyway migration.
- **Frontend auth** — an auth provider with login/logout, a `/login` page,
  protected routes (`/dashboard`, `/organization/users`), and role-based access
  control. The public `/` and `/status` pages remain.
- **Backend ticket workflow** — `GET /api/tickets`, `POST /api/tickets`,
  `GET /api/tickets/{id}`, `POST /api/tickets/{id}/assign`, and
  `POST /api/tickets/{id}/status`. A `TicketStateMachine` enforces valid
  transitions; invalid moves return `400`. Permissions are enforced per role and
  organization.
- **Frontend ticket workflow** — a ticket list page (`/tickets`), a create
  ticket form (`/tickets/new`), and a ticket detail page (`/tickets/:id`) with
  assignment and status controls. Nav links are role-gated: `PLATFORM_ADMIN`
  does not see "New Ticket" and cannot create tickets. The ticket list supports a
  `?sla=due_today` filter (in addition to all/due_soon/overdue/paused/resolved)
  that shows active tickets whose active SLA deadline falls on today's UTC date
  (first-response deadline for `NEW`/`TRIAGED`/`ASSIGNED` tickets, otherwise
  resolution deadline); filtering is performed client-side from the loaded ticket
  list.
- **Backend comments** — `GET /api/tickets/{id}/comments` and
  `POST /api/tickets/{id}/comments`. Comments have two visibility types:
  `CLIENT_VISIBLE` (staff, managers, and clients can read) and `INTERNAL`
  (staff and managers only). Filtering is enforced at the backend; clients never
  receive internal comments. `PLATFORM_ADMIN` can list but not create comments.
- **Frontend comment thread** — visible on the ticket detail page. Managers and
  staff can choose visibility; clients see only `CLIENT_VISIBLE` comments and can
  only post `CLIENT_VISIBLE`. Platform admin sees comments but has no composer.
- **Backend SLA tracking** — `SlaService` stamps `firstResponseDueAt` and
  `resolutionDueAt` on new tickets using fixed priority rules (LOW 24 h / 5 d;
  MEDIUM 8 h / 3 d; HIGH 4 h / 24 h; URGENT 1 h / 8 h). Status is recalculated
  on every transition: `WAITING_ON_CLIENT` → `PAUSED_WAITING_ON_CLIENT`;
  `RESOLVED`/`CLOSED` → `RESOLVED`; either deadline within 4 hours → `DUE_SOON`;
  any deadline past → `OVERDUE`; otherwise `ON_TRACK`. First-response SLA is
  evaluated while the ticket is in `NEW`/`TRIAGED`/`ASSIGNED`.
- **Frontend SLA views** — SLA status badge and active due date on the ticket
  list; filter chips (All / Due Soon / Overdue / Paused / Resolved / Due Today)
  with `?sla=` query param support; SLA status and both deadlines on the ticket
  detail page.
- **Backend dashboard APIs** — three endpoints (`GET /api/dashboard/summary`,
  `GET /api/dashboard/workload`, `GET /api/dashboard/activity`) scoped to the
  caller's organization. Summary fields: `openTickets`, `overdueTickets`,
  `dueToday`, `waitingOnClient`, `resolvedThisWeek`, `averageResolutionHours`
  (nullable). Workload rows per staff member include open/high-priority/overdue
  counts and nullable `averageResolutionHours`; `CLIENT_USER` receives an empty
  array from the workload endpoint and the frontend hides the table. Activity rows include ticket id, title, status,
  priority, SLA status, client name, assignee name, `updatedAt`, and
  `activeDueAt`. Flyway `V5` added dashboard indexes.
- **Frontend dashboard** — real metric cards (open, overdue, due today, waiting
  on client, resolved this week) backed by `GET /api/dashboard/summary`; a staff
  workload table (hidden for `CLIENT_USER`) backed by `GET /api/dashboard/workload`;
  a recent activity feed backed by `GET /api/dashboard/activity`; SLA filters;
  loading/error/empty states; and an SLA alert banner with deep links into the
  ticket list.
- **Backend weekly reports** — `POST /api/reports/weekly` generates a report for
  a client over a date range by querying tickets and `CLIENT_VISIBLE` comments
  (internal notes are excluded). `GET /api/reports/weekly` lists saved reports.
  `GET /api/reports/weekly/{id}` retrieves a single report. Reports are saved in
  the `weekly_reports` table (Flyway `V6`). `CLIENT_USER` is not permitted.
  `COMPANY_MANAGER` and `STAFF` are scoped to their own organization. `PLATFORM_ADMIN`
  may generate and retrieve reports across organizations.
- **Frontend weekly reports** — `/reports/weekly` route (accessible to
  `PLATFORM_ADMIN`, `COMPANY_MANAGER`, and `STAFF`); a Reports nav item; a client
  selector populated from the caller's visible tickets; `periodStart`/`periodEnd`
  date fields; a Generate Weekly Report button; a Markdown preview panel; Copy and
  Download Markdown controls; and a report history table showing saved reports.
- **Backend notifications** — `GET /api/notifications` returns notification job
  history. Six event types are recorded automatically by service hooks:
  `NEW_TICKET_SUBMITTED`, `TICKET_ASSIGNED`, `CLIENT_COMMENT_ADDED`,
  `TICKET_OVERDUE`, `TICKET_RESOLVED`, and `WEEKLY_REPORT_GENERATED`. A
  `NotificationWorker` periodically marks `PENDING` jobs as `SENT` (simulated
  delivery) and scans for overdue tickets with application-level deduplication.
  **No real email provider or Mailpit service is configured.** Local proof of
  delivery is the job history (status `SENT`) visible in the API and the
  Notifications page. Flyway `V7` creates the `notification_jobs` table.
  `CLIENT_USER` cannot access the notification history endpoint (`403`).
  `COMPANY_MANAGER` and `STAFF` see their own organization's jobs;
  `PLATFORM_ADMIN` sees all.
- **Backend file attachment metadata** — `POST /api/tickets/{id}/attachments`
  records attachment metadata; `GET /api/tickets/{id}/attachments` lists it.
  Request fields: `fileName`, `contentType`, `sizeBytes`, `storagePath`.
  **Metadata only — no binary upload, no binary download, and no actual file
  storage.** `PLATFORM_ADMIN` can view but cannot create (`403`).
  `COMPANY_MANAGER` and `STAFF` can view/create for own-org tickets.
  `CLIENT_USER` can view/create for their own tickets. Flyway `V7` also creates
  the `attachments` table.
- **Frontend notifications** — `/notifications` route with a Notifications nav
  item visible to `PLATFORM_ADMIN`, `COMPANY_MANAGER`, and `STAFF`. Lists
  notification job history (event type, status, created/updated timestamps, ticket
  id when present, report id when present, payload when present). Route and nav are
  hidden for `CLIENT_USER`; direct navigation bounces to `/dashboard`.
- **Frontend attachment metadata** — ticket detail page shows an Attachments
  section with a list of saved attachment records and a metadata-only create form
  (fileName, contentType, sizeBytes, storagePath). Form requires non-blank string
  fields and a positive byte size; trims whitespace; create form is hidden for
  `PLATFORM_ADMIN`.

Roles are `PLATFORM_ADMIN`, `COMPANY_MANAGER`, `STAFF`, and `CLIENT_USER`.
Organization isolation is enforced throughout: users can only see tickets in
their own organization (platform admin sees all).

Automatic ticket triage, public self-registration, refresh tokens, real email
delivery (SMTP/Mailpit/email provider), binary file storage, audit logs, live
deployment to a cloud host, and deeper production hardening are **not built yet
and planned for future work**. See
[BUILDING_PLAN.md](BUILDING_PLAN.md) for the roadmap.

## Example Generated Weekly Report

Below is representative output from `POST /api/reports/weekly`. The report is
returned as a `contentMarkdown` field and rendered in the UI.

```markdown
# Weekly Status Report — Acme Consulting

**Period:** 2026-06-01 to 2026-06-07

## Resolved This Week
- Runtime URGENT SLA check 1780826941378

## In Progress
- Runtime verification ticket
- Runtime smoke ticket

## Blocked
- No tickets in this category.

## Waiting on Client
- No tickets in this category.

## Next Steps
- Client-visible runtime update
```

"Next Steps" lines are sourced from `CLIENT_VISIBLE` comments created within
the report period from the selected client's tickets; internal notes are never
included.

## Stack

- **Backend:** Spring Boot (Java 21), Spring Security + JWT, PostgreSQL, Flyway
- **Frontend:** React, Vite, TypeScript, Material UI (MUI), React Router
- **DevOps:** Docker Compose, GitHub Actions CI

## Quick Start (under 5 minutes)

Requires Docker with Docker Compose.

```bash
cp .env.example .env
docker compose up --build
```

Then open:

- Sign-in page: <http://localhost:5173/login>
- Dashboard (after sign-in): <http://localhost:5173/dashboard>
- Ticket list (after sign-in): <http://localhost:5173/tickets>
- Create a ticket (manager, staff, or client): <http://localhost:5173/tickets/new>
- Ticket detail with comment thread: <http://localhost:5173/tickets/:id>
- Weekly report generator (manager/staff/admin): <http://localhost:5173/reports/weekly>
- Notification history (manager/staff/admin): <http://localhost:5173/notifications>
- Ticket attachments: visible on the ticket detail page
- Frontend status page (public): <http://localhost:5173/status>
- Backend health endpoint (public): <http://localhost:8080/api/health>

Sign in with any demo account below (the login page also has one-click fill
buttons). For running the backend and frontend as separate dev processes
(without Docker), see [docs/local-setup.md](docs/local-setup.md).

## Demo Accounts

Seeded locally by the Flyway migration `V2__seed_demo_accounts.sql`. These are
throwaway portfolio logins, not real secrets. The password for **every** demo
account is `Password123!`.

| Role | Email | Organization |
| --- | --- | --- |
| Platform Admin | `admin@clientflow.local` | ClientFlow Platform |
| Company Manager | `manager@acme.test` | Acme Consulting |
| Staff | `staff@acme.test` | Acme Consulting |
| Client | `client@acme.test` | Acme Consulting |

A second organization, **Globex Support**, is also seeded so you can see org
isolation in action — `manager@globex.test`, `staff@globex.test`, and
`client@globex.test` (same `Password123!` password). An Acme manager cannot read
Globex's roster, and vice versa.

## Running Tests

Backend (requires JDK 21; a Maven Wrapper is included, so **no system Maven is
needed**). The fast H2 unit/MockMvc suite runs everywhere; the
Testcontainers-backed tests — the `PostgresIntegrationTest` seed/FK checks and the
`FlywayMigrationValidationTest` migration check — run only when Docker is
available and skip cleanly otherwise (`@Testcontainers(disabledWithoutDocker=true)`).

Test counts (source of truth: `grep -rc '@Test' backend/src/test`):
- Baseline (pre-finish-&-harden): 126 `@Test` methods.
- Current: **144** `@Test` methods — **138 fast H2** + **6 Docker-gated**
  (`PostgresIntegrationTest` + `FlywayMigrationValidationTest`).
- Added by the finish-&-harden work: the migration-validation test, the prod
  JWT-secret validator test, the read-path no-write test, the resolved-at
  lifecycle + resolution-metric tests, the null-safe activity-sort test, and the
  Phase 3.1 request-id filter tests (`RequestIdFilterTest`, +4).

See `IMPLEMENTATION_LOG.md` at the repo root for the task-by-task status and the
exact "verify locally" commands.

```bash
cd backend
./mvnw test          # uses the wrapper; downloads Maven 3.9.x on first run
```

Frontend — lint + unit suite (105 tests baseline):

```bash
cd frontend
npm ci
npm run lint
npm test -- --run
```

Playwright E2E — 5 tests (requires the full Docker Compose stack running):

```bash
# Start the stack first:
docker compose up --build -d
# Then run E2E:
cd frontend
npm run test:e2e
# Or against a custom URL:
PLAYWRIGHT_BASE_URL=http://127.0.0.1:5173 npm run test:e2e
```
