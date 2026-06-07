# Capstone 7 — Weekly Client Report Generator

**Date:** 2026-06-07  
**Status:** Complete — all roles passed, tests green, runtime verified.

---

## Scope

Capstone 7 delivers a Weekly Client Report Generator on top of the Capstone 6
stack. Staff and managers can generate a structured Markdown report for a client
over a chosen date range. Reports are saved in the database, listed, and
retrievable by ID. `CLIENT_USER` is forbidden on all report endpoints. The
frontend exposes the feature at `/reports/weekly` behind a role guard.

---

## Role: Backend Claude (Implementer)

**What was done:**

- Created `WeeklyReport` JPA entity and `WeeklyReportRepository`.
- Wrote Flyway migration `V6__add_weekly_reports.sql` — creates the
  `weekly_reports` table with columns: `id`, `organization_id`, `client_id`,
  `generated_by_id`, `period_start`, `period_end`, `title`, `content_markdown`,
  `created_at`, `updated_at`. (`organization_name`, `client_name`, and
  `generated_by_name` are DTO fields derived through relationships, not stored
  columns.)
- Implemented `WeeklyReportService` — queries tickets for the given client and
  period, assembles Markdown sections (Resolved This Week, In Progress, Blocked,
  Waiting on Client, Next Steps), and persists the result. Internal notes are
  excluded at query time; Next Steps uses `CLIENT_VISIBLE` comments only.
- Implemented `WeeklyReportController` with three endpoints:
  - `POST /api/reports/weekly` — generate and save; returns `201 Created`.
  - `GET /api/reports/weekly` — list saved reports (org-scoped).
  - `GET /api/reports/weekly/{id}` — get by ID (org-scoped).
- Applied role enforcement: `CLIENT_USER` → `403`; `COMPANY_MANAGER`/`STAFF` →
  own org only; `PLATFORM_ADMIN` → any org.
- Wrote `GenerateReportRequest`, `WeeklyReportResponse` DTOs with all fields
  listed in the scope context.
- Added backend tests covering generate, list, get-by-id, and `CLIENT_USER` 403.

**Files changed:**

- `backend/src/main/java/com/clientflow/reports/WeeklyReport.java`
- `backend/src/main/java/com/clientflow/reports/WeeklyReportRepository.java`
- `backend/src/main/java/com/clientflow/reports/WeeklyReportService.java`
- `backend/src/main/java/com/clientflow/reports/WeeklyReportController.java`
- `backend/src/main/java/com/clientflow/reports/dto/GenerateReportRequest.java`
- `backend/src/main/java/com/clientflow/reports/dto/WeeklyReportResponse.java`
- `backend/src/main/resources/db/migration/V6__add_weekly_reports.sql`
- Backend test files under `src/test/java/com/clientflow/reports/`

**Verification commands run:**

```bash
cd backend && mvn test
```

**Result:** 105 tests passed, 0 failed.

**Known risks / caveats:** None blocking.

---

## Role: Backend Verifier — Poincare

**What was reviewed:**

- Inspected `WeeklyReportController` for role enforcement correctness.
- Inspected `WeeklyReportService` for org-scoping logic and exclusion of
  internal notes.
- Reviewed Flyway V6 migration for schema correctness.
- Ran `mvn test` to confirm test count and pass/fail status.

**Verification commands run:**

```bash
cd backend && mvn test
```

**Successful checks:**

- `POST /api/reports/weekly` — returns `201` with full response body.
- `GET /api/reports/weekly` — returns list with expected org scoping.
- `GET /api/reports/weekly/{id}` — returns `200`.
- `CLIENT_USER` call to list endpoint — returns `403`.
- All 105 backend tests passed.

**Failed checks:** None.

**Final status:** No blocking backend issues found.

---

## Role: Frontend Claude (Implementer)

**What was done:**

- Created `/reports/weekly` route behind `REPORT_ROLES`
  (`PLATFORM_ADMIN`, `COMPANY_MANAGER`, `STAFF`).
- Added Reports nav item (hidden for `CLIENT_USER`).
- Implemented `WeeklyReportPage` with:
  - Client selector populated from the caller's visible tickets (unique clients
    derived from the ticket list — no dedicated clients endpoint exists).
  - `periodStart` / `periodEnd` date fields.
  - Generate Weekly Report button calling `POST /api/reports/weekly`.
  - Markdown preview panel.
  - Copy to clipboard and Download Markdown (`.md` file) controls.
  - Report history table loaded from `GET /api/reports/weekly`.
- Added `formatLocalDate` helper to correctly display `LocalDate` ISO strings
  without timezone offset issues.
- Added frontend tests for the new page and API client calls.

**Files changed:**

- `frontend/src/pages/WeeklyReportPage.tsx` (includes `formatLocalDate` locally)
- `frontend/src/pages/WeeklyReportPage.test.tsx`
- `frontend/src/services/apiClient.ts` (added report API calls)
- `frontend/src/auth/roles.ts` (added `REPORT_ROLES`)
- `frontend/src/components/AppShell.tsx` (added Reports nav item)
- `frontend/src/App.tsx` (added `/reports/weekly` route)

**Verification commands run:**

```bash
cd frontend && npm test -- --run
cd frontend && npm run build
```

**Result:** 92 tests passed, 0 failed. Build passed (only the pre-existing Vite
large chunk warning, no new warnings).

**Known risks / caveats:** None blocking.

---

## Role: Frontend Verifier — Leibniz

**What was reviewed:**

- Inspected `WeeklyReportPage.tsx` for correct API calls, role gating, and
  Markdown preview rendering.
- Reviewed `formatLocalDate` (defined locally in `WeeklyReportPage.tsx`) for
  timezone-safe date display.
- Ran `npm test -- --run` and `npm run build`.

**Issue found (non-blocking, fixed during capstone):**

An initial implementation displayed `LocalDate` ISO strings with a browser
timezone offset that could render the period one day off for users in negative
UTC offsets. Frontend Claude fixed this by introducing `formatLocalDate`
(defined locally in `frontend/src/pages/WeeklyReportPage.tsx`), which parses
the string directly without passing through `new Date()`.

**Verification commands run:**

```bash
cd frontend && npm test -- --run
cd frontend && npm run build
```

**Successful checks after fix:**

- 92 tests passed.
- Build clean (existing Vite chunk warning only).
- Date display correct for all UTC offset scenarios.

**Failed checks:** None remaining after `formatLocalDate` fix.

**Final status:** No remaining frontend issues.

---

## Role: Runtime Orchestration

**Environment:** Docker Compose (Postgres + backend + frontend), all rebuilt to
apply Flyway V6.

**Verification steps and results:**

| Step | Result |
|---|---|
| `GET /api/health` | `{"status":"UP","service":"clientflow-backend"}` |
| `POST /api/reports/weekly` (manager@acme.test, Acme Client, 2026-06-01→2026-06-07) | `201 Created`, report id `20dcffe0-71f1-49f4-b5d5-2c2410a08833` |
| `GET /api/reports/weekly` (same token) | `200 OK`, list count 1 |
| `GET /api/reports/weekly/20dcffe0-71f1-49f4-b5d5-2c2410a08833` | `200 OK` |
| `GET /api/reports/weekly` (client@acme.test token) | `403 Forbidden` |
| Browser: manager@acme.test → `/reports/weekly` | Page loaded, client selector visible |
| Browser: select Acme Client, set period, Generate | Markdown preview displayed |
| Browser: Copy / Download | Controls present and functional |
| Browser: history table | Saved report row visible |

**All runtime checks passed.**

---

## Role: Product/Docs Claude

**What was done:**

- Updated `README.md`: capstone number, current-status narrative, added weekly
  report bullets to the implemented list, added example generated report output,
  removed weekly reports from future-goals wording, updated test counts
  (backend 105, frontend 92), added `/reports/weekly` to quick-start links.
- Updated `docs/api.md`: updated header capstone reference, added full weekly
  report endpoints section (POST, GET list, GET by id) with request/response
  examples and permission table, removed weekly reports from the Planned section.
- Updated `docs/architecture.md`: updated title and intro to Capstone 7, updated
  Current Components to reflect V6 migration and report domain, added Weekly
  Report Domain section, removed weekly reports from Not Built Yet.
- Updated `docs/local-setup.md`: updated Notes section to include weekly reports
  as implemented, added Weekly Report Smoke Test section with six steps.
- Created this capstone log.

**Accuracy constraints applied:**

- No claim of PDF export — all output is Markdown download.
- No claim of AI/LLM summarization — report is assembled from ticket data.
- No claim that `CLIENT_USER` can access reports — explicitly documented as `403`.
- No claim of a dedicated clients endpoint — frontend derives client list from
  visible tickets.
- Internal notes correctly described as excluded at the backend, not hidden
  client-side.

**Assumptions made:**

- The `title` field in the response follows the pattern
  `"Weekly Status Report — <organizationName>"` as set by `WeeklyReportService`
  using the organization name, confirmed during runtime verification.
- The history table shows all reports returned by `GET /api/reports/weekly`;
  no pagination was documented as implemented.

**Final status:** Documentation complete and consistent with the verified
implementation.
