# Capstone 6 — Dashboard and Workload View

**Date:** 2026-06-07  
**Milestone:** Capstone 6 — Dashboard and Workload View

---

## What each role did

### Backend Claude — Implementation

Implemented the three dashboard endpoints:

- Created `DashboardController`, `DashboardService`, and three response DTOs
  (`DashboardSummaryResponse`, `DashboardWorkloadRow`, `DashboardActivityRow`).
- `GET /api/dashboard/summary` — returns `openTickets`, `overdueTickets`,
  `dueToday`, `waitingOnClient`, `resolvedThisWeek`, and nullable
  `averageResolutionHours`.
- `GET /api/dashboard/workload` — returns one row per staff/manager with
  `userId`, `name`, `email`, `role`, `openTickets`, `highPriorityTickets`,
  `overdueTickets`, and nullable `averageResolutionHours`. Returns an empty
  array for `CLIENT_USER`; the frontend hides the table entirely.
- `GET /api/dashboard/activity` — returns recent activity rows with ticket
  `id`, `title`, `status`, `priority`, `slaStatus`, `clientName`,
  `assigneeName`, `updatedAt`, `activeDueAt`.
- Made `SlaService` helpers public for use by `DashboardService`.
- Added Flyway `V5` migration for dashboard performance indexes.

**Files changed:** `DashboardController.java`, `DashboardService.java`,
`DashboardSummaryResponse.java`, `DashboardWorkloadRow.java`,
`DashboardActivityRow.java`, `V5__add_dashboard_indexes.sql`.

### Backend Verifier — Poincare

- Inspected all backend dashboard files.
- Ran `mvn test` — **92 tests passed, 0 failures**.
- Verified org isolation (each dashboard endpoint scopes queries to the caller's
  organization) and null safety on `averageResolutionHours`.
- After a stale false-positive was clarified, had no blocking backend issues.
- **Non-blocking caveats noted:** platform workload derives platform rows from
  assignees present in scoped tickets; `activeDueAt` can resolve to
  `resolutionDueAt` for waiting-on-client rows.
- **Status: PASS — backend dashboard APIs, org scoping, and nullability verified.**

### Frontend Claude — Implementation

Initial implementation of the dashboard page backed by the real APIs:

- Replaced placeholder dashboard with real `GET /api/dashboard/summary` calls
  for metric cards (open, overdue, due today, waiting on client, resolved this
  week).
- Added staff workload table from `GET /api/dashboard/workload`; hidden
  entirely for `CLIENT_USER`.
- Added recent activity feed from `GET /api/dashboard/activity`.
- Added SLA filter chips and an SLA alert banner with deep links into
  `/tickets?sla=…`.
- Added loading, error, and empty states for all three data sections.
- Added `Due Today` filter chip to `TicketListPage` wired to `?sla=due_today`.

**Files changed:** `DashboardPage.tsx`, `TicketListPage.tsx`, `apiClient.ts`.

### Frontend Claude — Retry/Fix (due_today mismatch)

Runtime verification (see below) revealed that `/tickets?sla=due_today` was
returning resolved tickets. The fix was applied in `TicketListPage.isDueToday`
(client-side): resolved/closed tickets are now excluded before the UTC day
comparison. After the fix, the browser confirmed "Due Today (2)" showed only
active due-today rows, consistent with the dashboard summary count.

### Frontend Verifier — Leibniz

- Inspected `DashboardPage.tsx`, `TicketListPage.tsx`, and `apiClient.ts`.
- Ran `npm test -- --run` — **72 tests passed, 0 failures**.
- Ran `npm run build` — build succeeded with only a Vite large-chunk warning
  (no errors).
- Verified metric cards render correctly from summary data, workload table is
  hidden for CLIENT_USER, activity feed shows correct fields, and SLA alert
  banner deep-links work.
- **Final targeted pass:** verified `TicketListPage.isDueToday` excludes
  terminal statuses (`RESOLVED`/`CLOSED`) before the UTC day comparison, and
  confirmed existing SLA filters remain unchanged.
- **Final status: PASS.**

### Runtime Verification — Orchestrator

Performed Docker Compose end-to-end verification:

```
POSTGRES_HOST_PORT=55432 docker compose up -d --build
```

- Flyway applied `V5__add_dashboard_indexes.sql` cleanly on startup.
- `GET /api/health` returned `{"status":"UP","service":"clientflow-backend"}`.
- Authenticated as `manager@acme.test`; called all three dashboard endpoints —
  returned real Acme organization data.
- Browser verified:
  - Dashboard metric cards matched expected Acme ticket counts.
  - Staff workload table showed Acme staff rows.
  - Recent activity feed showed the latest Acme ticket updates.
  - `/tickets?sla=due_today` initially showed resolved tickets — **mismatch
    found**: the client-side `isDueToday` filter in `TicketListPage` was not
    excluding terminal statuses before the UTC day comparison.
  - After Frontend Claude applied the fix (excluding `RESOLVED`/`CLOSED` in
    `TicketListPage.isDueToday`), "Due Today (2)" showed only active due-today
    rows, consistent with the summary count.
- Screenshot capture: the in-app browser screenshot command timed out;
  screenshot captured via local headless Chrome/CDP connected to the
  same live Docker app and saved to `docs/screenshots/capstone-6-dashboard.png`.

### Product/Docs Claude — This Role

Updated documentation to reflect the completed Capstone 6 implementation:

- `README.md` — updated current build to Capstone 6, added feature bullets for
  dashboard APIs and frontend, added screenshot reference, updated test counts
  (92 backend / 72 frontend).
- `docs/api.md` — updated title/status to Capstone 6, added Dashboard endpoints
  section with auth/role behavior and response examples, added `due_today` filter
  section.
- `docs/architecture.md` — updated to Capstone 6, updated frontend component
  descriptions for workload/activity/due_today, added Dashboard Domain section,
  updated `V5` migration note.
- `docs/local-setup.md` — updated Notes section to include dashboard/workload
  view.
- Created this capstone log.

---

## Test and build evidence

| Check | Result |
|---|---|
| Backend `mvn test` | 92 tests passed, 0 failures |
| Frontend `npm test -- --run` | 72 tests passed, 0 failures |
| Frontend `npm run build` | Passed (Vite large-chunk warning only) |
| Docker `docker compose up -d --build` | Succeeded; Flyway applied V5 |
| `GET /api/health` | `{"status":"UP"}` |
| Dashboard APIs (authenticated) | Real Acme org data returned |
| Browser dashboard | Metrics, workload, activity all rendered correctly |
| `/tickets?sla=due_today` (post-fix) | Active due-today rows only, count matches dashboard |

---

## Runtime-found issue and fix

**Issue:** `/tickets?sla=due_today` returned resolved/closed tickets alongside
active ones, so the ticket list count disagreed with the dashboard "Due Today"
metric card.

**Root cause:** `TicketListPage.isDueToday` compared the active SLA deadline
date against today UTC but did not exclude terminal statuses (`RESOLVED`,
`CLOSED`) before the comparison.

**Fix:** Frontend Claude updated `TicketListPage.isDueToday` to exclude
`RESOLVED`/`CLOSED` tickets before the UTC day comparison. After the fix, "Due
Today (2)" showed only active due-today rows consistent with the dashboard
summary.

---

## Known risks

- `averageResolutionHours` is computed in-query without a background scheduler;
  on large datasets this query may become slow. Indexed columns mitigate this at
  current data volumes.
- The large-chunk Vite warning (dashboard bundle) is cosmetic; no functional
  impact.

---

**Final status: COMPLETE.**  
All implementation, verification, and runtime checks passed. Documentation updated.
