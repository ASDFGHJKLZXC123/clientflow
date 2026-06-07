# Capstone 3 — Ticket Workflow and State Machine

**Date completed:** 2026-06-07  
**Milestone:** Capstone 3 — Ticket Workflow and State Machine  
**Status:** Complete and independently verified

---

## Roles

| Role | Description |
|---|---|
| Implementer | Claude Code — backend implementation pass, then frontend implementation pass |
| Backend Verifier | Independent verification subagent (first pass) |
| Backend Fix Implementer | Claude Code — fix iteration 1 |
| Backend Re-verifier | Independent verification subagent (re-verification after fix) |
| Frontend Verifier | Independent verification subagent (first pass) |
| Frontend Fix Implementer | Claude Code — fix iteration 1 |
| Frontend Re-verifier | Independent verification subagent (re-verification after fix) |
| Product/Docs Owner | Claude Code — documentation pass (this log) |

---

## What Was Done

### Backend

A new `tickets` domain was added under
`backend/src/main/java/com/clientflow/tickets/`:

- **`Ticket`** — JPA entity mapped to the existing `tickets` table (created by
  `V1__create_foundation_schema.sql`). Fields: `id`, plus `organization`,
  `client`, and `assignee` entity references, `title`, `description` (nullable),
  `category`, `priority`, `status`, `firstResponseDueAt`, `resolutionDueAt`,
  `createdAt`, `updatedAt`.
- **`TicketCategory`** — enum: `BUG`, `FEATURE_REQUEST`, `BILLING`, `SUPPORT`,
  `ONBOARDING`, `GENERAL`.
- **`TicketPriority`** — enum: `LOW`, `MEDIUM`, `HIGH`, `URGENT`.
- **`TicketStatus`** — enum: `NEW`, `TRIAGED`, `ASSIGNED`, `IN_PROGRESS`,
  `WAITING_ON_CLIENT`, `BLOCKED`, `READY_FOR_REVIEW`, `RESOLVED`, `CLOSED`.
- **`TicketRepository`** — Spring Data JPA repository with entity-graph fetches
  for org/client/assignee, and per-role filtered list queries.
- **`TicketStateMachine`** — enforces valid status transitions via the status
  endpoint; TRIAGED→ASSIGNED is the only path in via the assignment endpoint.
- **`TicketService`** — list, get, create, assign, and status-transition
  operations with full permission enforcement.
- **`TicketController`** — five REST endpoints (see below).
- **DTOs** — `TicketResponse`, `CreateTicketRequest`, `AssignTicketRequest`,
  `StatusTransitionRequest`.

### Backend Endpoints

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/tickets` | List tickets (role-scoped) |
| `POST` | `/api/tickets` | Create a ticket |
| `GET` | `/api/tickets/{id}` | Get a single ticket |
| `POST` | `/api/tickets/{id}/assign` | Assign ticket and transition to ASSIGNED |
| `POST` | `/api/tickets/{id}/status` | Transition ticket status |

### Frontend

- **API client extension** — ticket types (`TicketStatus`, `TicketPriority`,
  `TicketCategory`, `Ticket`, `CreateTicketRequest`, etc.) and API functions
  (`listTickets`, `getTicket`, `createTicket`, `assignTicket`,
  `transitionTicketStatus`).
- **Role helpers** — `TICKET_CREATE_ROLES`, `canCreateTicket`,
  `canManageTickets`.
- **AppShell nav** — "Tickets" link for all authenticated users; "New Ticket"
  link for create-eligible roles (excludes `PLATFORM_ADMIN`).
- **Routes** — `/tickets`, `/tickets/new`, `/tickets/:id`.
- **Pages:**
  - `TicketListPage` — lists tickets with loading/error/empty states.
  - `CreateTicketPage` — create form with title, description, category,
    priority; submits to `POST /api/tickets`.
  - `TicketDetailPage` — displays ticket fields; assignment controls for
    managers/platform admin; status transition controls aligned with the backend
    state machine (TRIAGED→ASSIGNED is not offered via the status dropdown;
    assignment is done via the assign control).

---

## Backend Verifier — First Pass Findings

The backend verifier identified the following **required** issues:

1. **Platform admin wrong-org assignee bypass** — a `PLATFORM_ADMIN` could
   assign a ticket to a user from a different organization because the assignee
   same-org check was scoped only to `COMPANY_MANAGER`. `PLATFORM_ADMIN` bypassed
   it.
2. **TRIAGED→ASSIGNED possible via status endpoint** — the status transition
   endpoint accepted `ASSIGNED` as a target status, allowing a ticket to reach
   `ASSIGNED` without going through the assignment endpoint (and thus without
   setting `assignedToId`). Tickets could enter `ASSIGNED` with a null assignee.
3. **Invalid enum returns generic 500 risk** — passing an unrecognized enum
   value (`category`, `priority`, `status`) to the create or status endpoint
   could propagate as a `500` rather than a clean `400 Bad Request`.
4. **Missing tests** — the test suite did not cover the new ticket endpoints or
   state machine logic.

---

## Backend Fix Iteration 1

All four required issues were fixed:

- The assignee same-org check was extended to cover `PLATFORM_ADMIN` (the
  assignee must always be in the same organization as the ticket).
- `ASSIGNED` was removed from the set of statuses reachable via the status
  endpoint. The only path into `ASSIGNED` is the assignment endpoint.
- `GlobalExceptionHandler` was extended to handle `HttpMessageNotReadableException`
  so unknown enum values return `400` with a clear `ApiError` body.
- Backend unit/integration tests were added covering: ticket creation, list
  filtering, get, valid/invalid status transitions, assignment (including
  wrong-org assignee rejection), and permission checks per role.

---

## Backend Re-verification

The re-verifier reviewed the fix iteration and found **no remaining required
backend fixes**. All four issues from the first pass were confirmed resolved.
Backend tests passed: **30 tests, 0 failures, 0 errors, 0 skipped**.

> Note: inside the restricted sandbox Maven failed due to a Mockito/ByteBuddy
> self-attach limitation (`-XX:+EnableDynamicAgentLoading` not permitted). Tests
> were confirmed passing in the escalated/outside-sandbox environment with:
> ```bash
> JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home mvn test
> ```

---

## Frontend Verifier — First Pass Findings

The frontend verifier identified **test coverage gaps** only (no functional
regressions in the UI):

1. **False-positive TRIAGED→ASSIGNED test** — a test was asserting that the
   status dropdown offered `ASSIGNED` as an option for a TRIAGED ticket, which
   contradicts the backend constraint. The test should verify the option is
   absent.
2. **Create form test did not assert payload or token** — the form submission
   test confirmed the form rendered and submitted, but did not verify the
   request payload shape or that the Authorization header was sent.
3. **Route and nav role coverage missing** — tests did not cover that
   `PLATFORM_ADMIN` does not see "New Ticket" in the nav, and that
   `/tickets/new` is unreachable for that role.

---

## Frontend Fix Iteration 1

All three test gaps were addressed:

- The TRIAGED→ASSIGNED test was inverted: it now asserts `ASSIGNED` is **not**
  present in the status dropdown for a TRIAGED ticket.
- The create form test was extended to assert the submitted payload contains the
  correct fields and that the Authorization header carries the token.
- Nav and route tests were added covering `PLATFORM_ADMIN` (no "New Ticket"
  nav, redirect from `/tickets/new`) and `COMPANY_MANAGER`/`STAFF`/`CLIENT_USER`
  visibility.

---

## Frontend Re-verification

The re-verifier reviewed the fix iteration and found **no remaining required
frontend fixes**. All three gaps from the first pass were confirmed addressed.

- **Frontend tests:** `npm test` — **8 files, 27 tests, 0 failures**.
- **Frontend build:** `npm run build` — **passed, no errors**.

---

## Final Test Results

| Suite | Command | Result |
|---|---|---|
| Backend | `JAVA_HOME=.../openjdk@21 mvn test` | 32 tests, 0 failures |
| Frontend tests | `npm test` | 8 files, 27 tests, 0 failures |
| Frontend build | `npm run build` | Passed |

---

## Runtime Verification

Runtime verification was completed against the Docker Compose stack:

- `clientflow-backend` exposed on `http://127.0.0.1:8080`
- `clientflow-frontend` exposed on `http://localhost:5173`
- PostgreSQL exposed on host port `55432`

Verified API flow:

- `GET /api/health` returned `200` and `{ "status": "UP" }`.
- `client@acme.test` created a ticket and received `201` with `NEW`.
- `manager@acme.test` assigned the ticket to `staff@acme.test`; response
  returned `ASSIGNED`, assignee fields, and an advanced `updatedAt`.
- Invalid direct transition `ASSIGNED -> CLOSED` returned `400`.
- `staff@acme.test` transitioned the ticket to `IN_PROGRESS`; response returned
  an advanced `updatedAt`.
- `admin@clientflow.local` ticket creation returned `403`.

Verified browser/UI flow:

- Manager login via demo account reached `/dashboard` with the correct role and
  org context.
- `/tickets` rendered live ticket rows from the backend with no console errors.
- Ticket detail rendered status, metadata, assignment, and action controls with
  no console errors.
- `/tickets/new` submitted a browser-created ticket and navigated to the created
  ticket detail page.
- Mobile-width ticket list check at `390x844` showed no document-level
  horizontal overflow and no console errors.

---

## Done Criteria

All Capstone 3 done criteria were met:

- [x] Ticket creation works from UI to database.
- [x] Status transitions go through the backend state machine.
- [x] Invalid transitions return `400 Bad Request`.
- [x] Ticket list and detail are org-scoped (client cannot see another org's
      tickets; platform admin sees all).
- [x] Staff can update only assigned tickets (via status endpoint).
- [x] `PLATFORM_ADMIN` cannot create tickets.
- [x] Assignment requires active `STAFF`/`COMPANY_MANAGER` in the same org;
      wrong-org assignee returns `400`.
- [x] `CLIENT_USER` is forbidden from assignment and status transitions.
- [x] Tests cover valid and invalid transitions, permission checks, and create
      form behavior.
- [x] Frontend aligns with backend: TRIAGED→ASSIGNED is not offered via the
      status dropdown.
- [x] Loading, error, and empty states are present on all ticket pages.

---

## Product/Docs Verifier — First Pass Findings

The Product/Docs verifier reviewed `docs/api.md`, this log, and `BUILDING_PLAN.md`
against the actual implemented code and identified the following **required**
accuracy issues:

1. **`assignedToId` stale field name** — `docs/api.md` list response example and
   create-response description used `assignedToId`; the actual `TicketResponse`
   DTO exposes `assigneeId`, `assigneeName`, `assigneeEmail`. This log also
   incorrectly listed `assignedToId` and `slaStatus` as `Ticket` entity fields.
2. **`UpdateTicketStatusRequest` stale DTO name** — the actual DTO is
   `StatusTransitionRequest`.
3. **`updateTicketStatus` stale frontend function name** — the actual function is
   `transitionTicketStatus`.
4. **Backend fix description inaccurate** — the log said `@JsonCreator` /
   `@EnumValidator` guards were added; the actual fix was extending
   `GlobalExceptionHandler` to handle `HttpMessageNotReadableException`.
5. **Wrong-org assignee error code wrong** — the log done-criteria line and
   `docs/api.md` assign section both said `403`; the actual response is `400`.
6. **Hidden ticket visibility wrong** — `docs/api.md` said `GET /api/tickets/{id}`
   returns `404` for tickets not visible to the caller; the actual behavior is
   `403` for visibility-forbidden tickets and `404` only for nonexistent tickets.
7. **`description` incorrectly marked required** — `docs/api.md` listed
   `description` as required; it is optional.
8. **`BUILDING_PLAN.md` portfolio pitch implied future features are built** —
   the portfolio positioning paragraph and `## 2` opening blurb described SLA
   tracking, internal notes/comments, notifications, and weekly reports as
   current capabilities.
9. **`BUILDING_PLAN.md` tickets schema mixed target/actual** — the 8.3 schema
   block presented as current included `assigned_to_id`, `sla_status`,
   `resolved_at`, `closed_at`, and `description TEXT NOT NULL`, which do not
   match the actual V1 schema (`assignee_id`, no `sla_status`, nullable
   `description`).
10. **`BUILDING_PLAN.md` client create rule wrong** — Capstone 3 context line
    said "client forbidden from create/assign/status"; clients CAN create tickets;
    only `PLATFORM_ADMIN` cannot.

---

## Product/Docs Fix Iteration 1

All ten accuracy issues were fixed:

- `docs/api.md` list response example updated to include `organizationName`,
  `clientName`, `clientEmail`, `assigneeId`, `assigneeName`, `assigneeEmail`
  (replacing `assignedToId`).
- `docs/api.md` `description` field corrected to optional.
- `docs/api.md` create-response note updated to reference
  `assigneeId`/`assigneeName`/`assigneeEmail` (not `assignedToId`).
- `docs/api.md` `GET /api/tickets/{id}` visibility behavior corrected: `403`
  for forbidden-visible tickets, `404` for nonexistent.
- This log's `Ticket` entity field list corrected: `assignedToId` and `slaStatus`
  removed; `organization`/`client`/`assignee` references and
  `firstResponseDueAt`/`resolutionDueAt` recorded instead.
- This log's DTO list corrected: `UpdateTicketStatusRequest` → `StatusTransitionRequest`.
- This log's frontend function corrected: `updateTicketStatus` → `transitionTicketStatus`.
- This log's backend fix description corrected: `@JsonCreator`/`@EnumValidator`
  replaced with `GlobalExceptionHandler` handling `HttpMessageNotReadableException`.
- This log's done-criteria wrong-org assignee error corrected: `403` → `400`.
- `BUILDING_PLAN.md` portfolio positioning paragraph reworded so SLA tracking,
  internal notes/comments, notifications, and weekly reports are described as
  target/roadmap capabilities rather than currently built.
- `BUILDING_PLAN.md` 8.3 tickets schema labeled as target/future schema and
  annotated to distinguish from the actual V1 table columns.
- `BUILDING_PLAN.md` Capstone 3 context line corrected: clients CAN create
  tickets; only `PLATFORM_ADMIN` is forbidden from ticket creation.

---

## Backend Fix Iteration 2 (2026-06-07) — updatedAt timestamp consistency

**Issue found during runtime verification:** `POST /api/tickets/{id}/assign` and
`POST /api/tickets/{id}/status` returned a response body where `updatedAt` equaled
`createdAt`. A follow-up `GET` showed `updatedAt` persisted correctly. Root cause:
`@PreUpdate` fires at flush/commit time, after `TicketService.toResponse()` already
read the stale in-memory value.

**Fix:** Added a `touch()` method to `Ticket` that sets `updatedAt = Instant.now()`
immediately. `TicketService.assignTicket` and `TicketService.transitionStatus` now
call `ticket.touch()` before `toResponse()`, so the mutation response reflects the
current timestamp. `@PreUpdate` overwrites with a near-identical value at flush —
no conflict.

**Tests added:** Two new integration tests in `TicketFlowTest`:
- `assignResponseUpdatedAtAdvancesFromCreatedAt` — asserts assign response
  `updatedAt` is strictly after `createdAt`.
- `statusTransitionResponseUpdatedAtAdvancesFromCreatedAt` — same assertion for
  the status transition response.

**Files changed:** `Ticket.java`, `TicketService.java`, `TicketFlowTest.java`.

**Test result:** 32 tests, 0 failures, 0 errors, 0 skipped.

---

## Product/Docs Fix Iteration 2 (2026-06-07)

Three remaining accuracy issues in `BUILDING_PLAN.md` fixed:

- Lines 7 and 36: opening and project-summary sentences that stated SLA deadlines,
  internal/client notes, automated triage, and weekly reports as current behavior
  reworded to distinguish them as roadmap/future capabilities.
- Line 949 (MVP Levels intro): removed "tickets" from the not-yet-built
  parenthetical; Capstone 3 ticket CRUD and status lifecycle are built and
  checked. Updated reference from "Capstone 1/2" to "Capstone 1/2/3".
- Section 20 (README template): labeled template as final-state, split Features
  into current built list and Planned Features list, and removed unbuilt
  capabilities (SLA, internal notes, reports, notifications, audit logs,
  Testcontainers) from the current Features block.

No source code, tests, or config files were changed.

---

## Not-Built Scope (Future Capstones)

The following capabilities are **not** part of Capstone 3 and remain future work:

- **Comments and internal notes** — `ticket_comments` table, internal vs
  client-visible visibility, comment thread UI (Capstone 4).
- **SLA deadline tracking** — SLA deadline calculation, overdue detection,
  `WAITING_ON_CLIENT` SLA pause, dashboard SLA cards (Capstone 5).
- **Weekly client report generator** — report generation service,
  `weekly_reports` table, report preview UI (Capstone 7).
- **Email notifications** — notification job table, background worker, Mailpit
  integration (Capstone 8).
- **File attachments** — attachment metadata, upload UI (Capstone 8).
- **Testcontainers integration tests** — full database-backed integration tests
  using a containerized PostgreSQL instance (Capstone 9).
- **CI/CD and deployment** — production environment config, live deployment,
  deployment guide (Capstone 9).
