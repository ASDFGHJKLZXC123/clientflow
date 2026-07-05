# ClientFlow Architecture — Capstone 9

Capstone 9 adds Testing/CI/Deployment/Final Polish on top of the Capstone 8
Notifications and File Attachment Metadata, the Capstone 7 Weekly Client Report
Generator, the Capstone 6 Dashboard and Workload View, the Capstone 5 SLA
tracking layer, and the Capstone 4 comment domain. The foundation components
(Docker Compose, CI, PostgreSQL/Flyway, the health/status flow) remain as
established in Capstone 1. Auth, JWT, and org isolation remain as established
in Capstone 2.

## Current Components

- **Frontend** — React + Vite (TypeScript, MUI) dev server on port **5173**.
  Public `/` and `/status` pages, a `/login` page, protected `/dashboard` and
  `/organization/users` pages, ticket pages (`/tickets`, `/tickets/new`,
  `/tickets/:id`), SLA views, a weekly report generator at `/reports/weekly`
  (accessible to `PLATFORM_ADMIN`, `COMPANY_MANAGER`, `STAFF`), a Notifications
  page at `/notifications` (accessible to `PLATFORM_ADMIN`, `COMPANY_MANAGER`,
  `STAFF`; hidden and blocked for `CLIENT_USER`), and an Attachments section on
  the ticket detail page with a metadata-only create form.
- **Backend** — Spring Boot (Java 21) on port **8080**. Exposes the auth, org
  roster, ticket, comment, dashboard, weekly report, notification, and attachment
  metadata endpoints, all secured by a stateless JWT filter chain. Ticket
  responses include SLA fields computed by `SlaService`. Dashboard endpoints are
  scoped per org and per role. Weekly report endpoints generate and persist
  Markdown reports. Notification jobs are created by service hooks and processed
  by `NotificationWorker`. **No real email provider is configured;** delivery is
  simulated by the worker marking jobs `SENT`.
- **Database** — PostgreSQL with Flyway-managed migrations. `V1` creates the
  `organizations`, `users`, and `tickets` tables (same-org composite foreign
  keys); `V2` seeds demo organizations and users; `V3` creates the
  `ticket_comments` table with a `visibility` column (`INTERNAL` |
  `CLIENT_VISIBLE`) and same-org composite FK constraints; `V4` adds the
  `sla_status` column to `tickets` with a default of `ON_TRACK` and indexes on
  `sla_status` and `(organization_id, sla_status)`; `V5` adds dashboard
  performance indexes; `V6` creates the `weekly_reports` table; `V7` creates the
  `notification_jobs` and `attachments` tables; `V8` adds the `resolved_at`
  timestamp to `tickets` (stamped when a ticket enters `RESOLVED`, preserved
  through `RESOLVED -> CLOSED`) plus an index, so resolution metrics are computed
  from the real resolution time instead of the mutable `updated_at` proxy.

## Backend Auth & Security

- **Security filter chain** (`SecurityConfig`) — CSRF disabled, stateless
  sessions, and a `JwtAuthenticationFilter` placed before the username/password
  filter. `POST /api/auth/login` and the health (and, locally, the OpenAPI)
  paths are public; every other request must be authenticated.
- **JWT** — `AuthService` verifies credentials (bcrypt via Spring's
  `PasswordEncoder`) and `JwtTokenService` mints/parses signed tokens
  (`JwtProperties` binds the secret and a default 3600s expiry). The filter
  rejects malformed/expired tokens with a JSON `401`; it never falls through to
  a `500`.
- **Roles & isolation** — a token carries a single `ROLE_<role>` authority.
  `OrganizationUsersController` enforces that `PLATFORM_ADMIN` may read any
  organization, `COMPANY_MANAGER`/`STAFF` only their own, and `CLIENT_USER`
  none. The ticket domain applies equivalent per-role filtering.
- **Consistent errors** — `RestSecurityErrorHandler` renders `401`/`403` as the
  same `ApiError` JSON shape used elsewhere in the API.

## Ticket Domain

The ticket domain lives under
`backend/src/main/java/com/clientflow/tickets/` and has four layers:

### Entity and enums

`Ticket` maps to the `tickets` table. `TicketStatus`, `TicketPriority`, and
`TicketCategory` are Java enums stored as strings in the database. Unknown enum
values in API requests are rejected with `400`.

### Repository

`TicketRepository` provides entity-graph fetches (to avoid N+1 on
org/client/assignee) and per-role list queries:

- `PLATFORM_ADMIN` — all tickets.
- `COMPANY_MANAGER`, `STAFF` — all tickets where `organizationId` matches the
  caller.
- `CLIENT_USER` — only tickets where `clientId` matches the caller.

### State machine

`TicketStateMachine` is the single authority for valid status transitions. The
transition map is:

```
NEW            → TRIAGED
TRIAGED        → (only reachable via assign endpoint → ASSIGNED)
ASSIGNED       → IN_PROGRESS
IN_PROGRESS    → READY_FOR_REVIEW | BLOCKED | WAITING_ON_CLIENT
BLOCKED        → IN_PROGRESS
WAITING_ON_CLIENT → IN_PROGRESS
READY_FOR_REVIEW → RESOLVED
RESOLVED       → CLOSED
```

The `POST /api/tickets/{id}/status` endpoint does **not** accept `ASSIGNED` as
a target; `ASSIGNED` is only reachable through `POST /api/tickets/{id}/assign`.
This prevents tickets from reaching `ASSIGNED` without a real assignee.

### Permission model

| Operation | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| List / get | All orgs | Own org | Own org | Own tickets |
| Create | Forbidden (`403`) | Own org | Own org | Own org |
| Assign | Any org | Own org | Forbidden | Forbidden |
| Status transition | Yes | Yes | Assigned staff only | Forbidden |

Assign additionally requires the assignee to be an **active** user with role
`STAFF` or `COMPANY_MANAGER` in the **same organization as the ticket**. A
wrong-org or wrong-role assignee returns `400`.

### Service and controller

`TicketService` implements all five operations and enforces the permission model.
`TicketController` exposes them as REST endpoints (see `docs/api.md`).

## Comment Domain

The comment domain lives under
`backend/src/main/java/com/clientflow/tickets/` alongside the ticket domain
(same package). It has the same four-layer structure as the ticket domain.

### Entity and enums

`TicketComment` maps to the `ticket_comments` table. `CommentVisibility` is a
Java enum with values `INTERNAL` and `CLIENT_VISIBLE`, stored as a string.

### Repository

`TicketCommentRepository` provides queries filtered by ticket and (for client
callers) by visibility.

### Permission and visibility model

| Operation | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| List (GET) | All visibility, any org | All visibility, own org | All visibility, own org | CLIENT_VISIBLE only, own tickets |
| Create (POST) | `403` | Any visibility, own org | Any visibility, own org | CLIENT_VISIBLE only, own tickets |

`CLIENT_USER` attempting to create an `INTERNAL` comment receives `403`.
`PLATFORM_ADMIN` attempting to create any comment receives `403`.
Blank `body` returns `400`. Invalid `visibility` value returns `400`.

The backend filters comments before building the response — clients never
receive `INTERNAL` comment data from the API.

### Service and controller

`CommentService` enforces the permission and visibility model.
`TicketController` exposes the two comment endpoints (see `docs/api.md`).

## SLA Domain

`SlaService` is the single authority for SLA deadline calculation and status
evaluation. It is called by `TicketService` at three points:

- **On ticket creation** (`applyDeadlines`) — sets `firstResponseDueAt` and
  `resolutionDueAt` based on the ticket's priority.
- **On every status transition** (`recalculate`) — re-evaluates `slaStatus` and
  persists it to the `tickets` table.
- **On ticket response mapping** (`computeStatus`) — recomputes SLA status
  into a local value when building `TicketResponse`, so callers always receive
  fresh due-soon/overdue data without requiring a background scheduler and
  read-only GET/list paths do not mutate managed entities.

### TicketSlaStatus enum

`ON_TRACK`, `DUE_SOON`, `OVERDUE`, `PAUSED_WAITING_ON_CLIENT`, `RESOLVED`.

### Priority deadline rules

| Priority | First response | Resolution |
|---|---|---|
| `LOW` | 24 h | 5 days |
| `MEDIUM` | 8 h | 3 days |
| `HIGH` | 4 h | 24 h |
| `URGENT` | 1 h | 8 h |

### Evaluation logic

- First-response deadline is included in the DUE_SOON/OVERDUE check while ticket
  status is `NEW`, `TRIAGED`, or `ASSIGNED`; moving to `IN_PROGRESS` or later
  satisfies the first-response SLA.
- `WAITING_ON_CLIENT` ticket status returns `PAUSED_WAITING_ON_CLIENT`.
- `RESOLVED` or `CLOSED` returns `RESOLVED`.
- DUE_SOON window is 4 hours for any active deadline.
- Tickets migrated before the SLA tracking slice with null deadline fields
  remain `ON_TRACK` (null-safe guards prevent NPEs).

### Response DTOs

`TicketResponse` includes `slaStatus`, `firstResponseDueAt`, and
`resolutionDueAt` on every ticket endpoint.

## Frontend Comment Thread

The ticket detail page (`/tickets/:id`) includes a comment thread below the
ticket fields:

- Loading, error, and empty states.
- Each comment shows: author name, role, visibility badge, timestamp, and body.
- **Manager/staff** — visibility selector (`INTERNAL` or `CLIENT_VISIBLE`) and
  submit composer.
- **Client** — composer present, visibility forced to `CLIENT_VISIBLE`, selector
  not shown.
- **Platform admin** — thread visible; no composer rendered.

## Seed Demo Accounts

`V2__seed_demo_accounts.sql` seeds three organizations (ClientFlow Platform,
Acme Consulting, Globex Support) and their users with deterministic UUIDs and a
shared `Password123!` bcrypt-hashed password. The migration is idempotent
(`ON CONFLICT DO NOTHING`). The two tenant orgs (Acme, Globex) exist so org
isolation is observable. See [README.md](../README.md) for the account table.

## Frontend Auth

- **Auth provider** (`AuthContext`) — holds the session, exposes `login`/
  `logout`, and mirrors the token + profile to `localStorage` so a refresh keeps
  the user signed in. On mount it re-validates any stored token against
  `GET /api/auth/me` and drops it if rejected.
- **Protected routes** (`ProtectedRoute`) — show a spinner while the session is
  being restored, redirect unauthenticated visitors to `/login` (remembering the
  intended destination), and bounce users lacking an allowed role to the
  dashboard.
- **API client** (`apiClient`) — wraps auth, org roster, and ticket API calls,
  attaching the bearer token and surfacing non-2xx responses as a typed
  `ApiError`.

## Frontend Ticket Pages

- **`TicketListPage`** (`/tickets`) — displays all visible tickets for the
  caller's role with SLA status badges and the active due date; filter chips
  (All / Due Soon / Overdue / Paused / Resolved / Due Today) sync with the
  `?sla=` query param for bookmarkable URLs. All `?sla=` filtering (including
  `due_today`) is performed client-side after fetching the full ticket list from
  `GET /api/tickets`. The `due_today` chip filters by the active SLA deadline
  (`firstResponseDueAt` for `NEW`/`TRIAGED`/`ASSIGNED`, otherwise
  `resolutionDueAt`) against today's UTC date and excludes `RESOLVED`/`CLOSED`
  tickets. Loading, error, and empty states are present.
- **`CreateTicketPage`** (`/tickets/new`) — form with title, description,
  category, and priority fields. Submits to `POST /api/tickets`. Not accessible
  to `PLATFORM_ADMIN` (nav link hidden; route redirects to dashboard).
- **`TicketDetailPage`** (`/tickets/:id`) — displays ticket fields, SLA status
  chip, and both deadlines (`firstResponseDueAt`, `resolutionDueAt`) beneath the
  ticket header; for managers and platform admin, assignment controls; for
  permitted roles, a status transition dropdown aligned with the state machine
  (`ASSIGNED` is not offered as a status option; use the assignment control to
  reach it).
- **Dashboard** (`/dashboard`) — metric cards (open tickets, overdue, due today,
  waiting on client, resolved this week) backed by `GET /api/dashboard/summary`;
  a staff workload table (hidden for `CLIENT_USER`) backed by
  `GET /api/dashboard/workload`; a recent activity feed backed by
  `GET /api/dashboard/activity`; SLA filters; loading/error/empty states; and
  an SLA alert banner with deep links into the ticket list.

## Dashboard Domain

The dashboard domain lives under
`backend/src/main/java/com/clientflow/dashboard/`.

- **`DashboardController`** — exposes the three endpoints and delegates to
  `DashboardService`.
- **`DashboardService`** — runs org-scoped queries for summary counts,
  workload aggregates, and recent activity. `CLIENT_USER` receives an empty
  array from the workload endpoint; the frontend hides the workload table.
- **Response DTOs** — `DashboardSummaryResponse`, `DashboardWorkloadRow` (list),
  `DashboardActivityRow` (list). `averageResolutionHours` is `Double` (nullable)
  on both summary and workload rows.

## Docker Compose

Three services: `postgres` (PostgreSQL with a healthcheck and a named data
volume), `backend` (built from `./backend`, waits for Postgres to be healthy),
and `frontend` (built from `./frontend`, depends on the backend). The frontend
proxies `/api` requests to the backend service.

## CI

GitHub Actions runs on push and pull request with five jobs:

- **backend** — JDK 21, `./mvnw -B test` (144 tests: 138 fast H2/MockMvc tests
  and 6 Docker-gated Postgres/Testcontainers tests that skip cleanly when Docker
  is unavailable).
- **backend-docker** — `docker build` of the backend image to catch
  Dockerfile/compile regressions.
- **frontend** — Node 20.19, `npm ci`, `npm run lint`, `npm test -- --run`
  (105 Vitest unit tests), `npm run build`.
- **frontend-docker** — `docker build` of the frontend image.
- **e2e** — Playwright Chromium E2E job (depends on backend + frontend passing):
  installs frontend deps, installs Chromium via `npx playwright install --with-deps chromium`,
  starts the Docker Compose stack (`docker compose up -d --build`), waits for
  backend health (`/api/health`) and frontend HTTP readiness, runs
  `npm run test:e2e` with `PLAYWRIGHT_BASE_URL=http://127.0.0.1:5173`, uploads
  Playwright traces/screenshots as artifacts on failure, and always tears down
  the stack with `docker compose down -v`.

## Testing Layers

```
┌─────────────────────────────────────────────────────────────┐
│  Playwright E2E  (5 tests, Chromium)                        │
│  Full Docker Compose stack — backend + frontend + Postgres   │
│  Covers: login, ticket creation, manager assignment,         │
│          staff internal/client-visible comments,             │
│          client privacy, and weekly report generation        │
├─────────────────────────────────────────────────────────────┤
│  Postgres / Testcontainers  (6 tests, Docker-gated)         │
│  Real Postgres container via Testcontainers                  │
│  Validates: Flyway migrations apply+validate on real         │
│             Postgres + seeded-data correctness              │
│  Skipped automatically when Docker is unavailable           │
├─────────────────────────────────────────────────────────────┤
│  Backend unit + MockMvc  (138 tests)                        │
│  Spring Boot test slice with H2 in-memory DB                │
│  Covers: auth, tickets, comments, SLA, reports, notifs,     │
│          attachments, dashboard — all layers                 │
├─────────────────────────────────────────────────────────────┤
│  Frontend unit  (105 tests, Vitest + jsdom)                 │
│  Component and hook tests, API-client mock stubs            │
└─────────────────────────────────────────────────────────────┘
```

Each layer catches a different class of defect: unit tests catch logic errors
fast; MockMvc tests catch controller/security misconfigurations; Testcontainers
catches migration SQL issues; Playwright E2E catches integration and UI regressions.

## Weekly Report Domain

The weekly report domain lives under
`backend/src/main/java/com/clientflow/reports/`.

- **`WeeklyReportController`** — exposes the three endpoints and delegates to
  `WeeklyReportService`.
- **`WeeklyReportService`** — queries tickets for the specified client and period,
  assembles Markdown sections (Resolved This Week, In Progress, Blocked, Waiting
  on Client, Next Steps), saves the result to `weekly_reports`, and returns a
  `WeeklyReportResponse`. Internal notes are excluded; Next Steps uses
  `CLIENT_VISIBLE` comments only.
- **`WeeklyReport`** — JPA entity mapped to `weekly_reports`. Table columns:
  `id`, `organization_id`, `client_id`, `generated_by_id`, `period_start`,
  `period_end`, `title`, `content_markdown`, `created_at`, `updated_at`.
  `organizationName`, `clientName`, and `generatedByName` are resolved through
  JPA relationships and surfaced only in `WeeklyReportResponse` (the response DTO).
- **Permission model** — `CLIENT_USER` is forbidden on all three endpoints.
  `COMPANY_MANAGER` and `STAFF` are own-org scoped. `PLATFORM_ADMIN` may
  generate and retrieve reports across organizations.

## Notification Domain

The notification domain lives under
`backend/src/main/java/com/clientflow/notifications/`.

- **`NotificationJob`** — JPA entity mapped to `notification_jobs`. Columns:
  `id`, `organization_id`, `ticket_id`, `report_id`, `event_type`,
  `recipient_id`, `payload` (plain string or null), `status`, `created_at`,
  `updated_at`.
- **`NotificationEventType`** — `NEW_TICKET_SUBMITTED`, `TICKET_ASSIGNED`,
  `CLIENT_COMMENT_ADDED`, `TICKET_OVERDUE`, `TICKET_RESOLVED`,
  `WEEKLY_REPORT_GENERATED`.
- **`NotificationStatus`** — `PENDING`, `SENT`, `FAILED`.
- **`NotificationWorker`** — scheduled component that (a) marks all `PENDING`
  jobs `SENT` (simulated delivery — no real email is sent) and (b) scans for
  tickets whose `resolutionDueAt` has passed and whose status is not resolved/
  closed, creating a `TICKET_OVERDUE` job per ticket. Deduplication is
  application-level: the scanner checks for an existing `TICKET_OVERDUE` job for
  each ticket before inserting. In the test profile the scheduler is disabled;
  tests invoke the worker and scanner methods directly.
- **Event hooks** — `TicketService` creates `NEW_TICKET_SUBMITTED`,
  `TICKET_ASSIGNED`, `TICKET_RESOLVED` jobs. `CommentService` creates
  `CLIENT_COMMENT_ADDED` only when a `CLIENT_USER` posts a `CLIENT_VISIBLE`
  comment; the recipient is the ticket assignee if present.
  `WeeklyReportService` creates `WEEKLY_REPORT_GENERATED`.
- **`NotificationController`** — exposes `GET /api/notifications`. Access is
  role-scoped: `CLIENT_USER` forbidden; `COMPANY_MANAGER`/`STAFF` own org;
  `PLATFORM_ADMIN` all orgs.

## Attachment Metadata Domain

The attachment metadata domain lives under
`backend/src/main/java/com/clientflow/attachments/`.

- **`Attachment`** — JPA entity mapped to `attachments`. Columns: `id`,
  `organization_id`, `ticket_id`, `uploaded_by_id`, `file_name`,
  `content_type`, `size_bytes`, `storage_path`, `created_at`. No binary data is
  stored; `storagePath` is a logical pointer only.
- **`AttachmentController`** — exposes `POST /api/tickets/{id}/attachments`
  (create metadata) and `GET /api/tickets/{id}/attachments` (list metadata).
  `PLATFORM_ADMIN` may list but not create (`403`). `COMPANY_MANAGER`/`STAFF`
  can list/create for own-org tickets. `CLIENT_USER` can list/create for their
  own tickets.

## Frontend Attachment and Notifications Surfaces

- **Attachments section** on `TicketDetailPage` (`/tickets/:id`) — lists saved
  attachment metadata records (fileName, contentType, sizeBytes, storagePath,
  uploader, date) and renders a metadata-only create form. Form is hidden for
  `PLATFORM_ADMIN`. Validation requires non-blank string fields and a positive
  `sizeBytes`; string fields are trimmed before submission.
- **`NotificationsPage`** (`/notifications`) — lists notification job history
  (event type, status, created/updated timestamps, ticket id when present,
  report id when present, payload when present) for the caller's visible scope.
  Route and nav item are rendered only for `PLATFORM_ADMIN`, `COMPANY_MANAGER`,
  and `STAFF`; `CLIENT_USER` is bounced to `/dashboard`.

## Not Built Yet

The following are planned for later work and are **not implemented**: automatic
ticket triage, public self-registration and refresh tokens, customizable
per-organization SLA rules, scheduled SLA recalculation jobs, real email
delivery (SMTP / Mailpit / email provider), `TICKET_DUE_SOON` and
`INTERNAL_STATUS_CHANGED` notification events, binary file upload/download/
storage, audit logs, and live deployment to a cloud host.
