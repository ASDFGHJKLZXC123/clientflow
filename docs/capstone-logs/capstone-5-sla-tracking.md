# Capstone 5 — SLA Tracking

**Date:** 2026-06-07  
**Milestone:** SLA deadline tracking, status badges, and dashboard attention view  
**Status:** Complete; tests passing; Docker/API/browser runtime verified

---

## Role history

| Pass | Role | Summary |
|---|---|---|
| 1 | Implementer (Claude Code) | Backend SLA domain, V4 migration, frontend badges/filters/dashboard |
| 2 | Backend Verifier (independent subagent) | Found first-response deadline gap: first-response SLA was not evaluated against DUE_SOON/OVERDUE while still pending |
| 3 | Implementer fix iteration 1 (Claude Code) | Fixed `SlaService.computeStatus` to evaluate firstResponseDueAt alongside resolutionDueAt when first response is pending; updated tests |
| 4 | Backend Re-verifier (independent subagent) | All backend checks passed; cleared backend |
| 5 | Frontend Verifier (independent subagent) | Found three issues: dashboard "View all overdue" link was misleading because TicketListPage did not read the `?sla=` query param; active due date showed first-response deadline even after first response was satisfied; single ButtonGroup for filter chips likely overflowed on narrow screens |
| 6 | Implementer fix iteration 2 (Claude Code) | Fixed TicketListPage to read `?sla=` query param on load; corrected active due date logic to switch to resolution deadline once first response is satisfied; addressed ButtonGroup overflow for narrow viewports |
| 7 | Frontend Re-verifier (independent subagent) | All frontend checks passed; cleared frontend |
| 8 | Product/Docs (this pass) | Documentation only; no source or test changes |
| 9 | Runtime verification (orchestrator) | Rebuilt Docker stack, applied Flyway V4, verified API SLA flows, ticket list filters, dashboard cards, ticket detail SLA fields, responsive filter wrapping, and browser console |

---

## What was done

### Backend / data

- **V4__add_sla_status.sql** — adds `sla_status VARCHAR(50) NOT NULL DEFAULT 'ON_TRACK'` to `tickets` plus a plain index on `sla_status` and a composite index on `(organization_id, sla_status)`. The deadline fields `first_response_due_at` and `resolution_due_at` already existed on the `Ticket` entity after the Capstone 3 migration; this capstone wires them fully through the service and response DTOs.
- **`TicketSlaStatus` enum** — `ON_TRACK`, `DUE_SOON`, `OVERDUE`, `PAUSED_WAITING_ON_CLIENT`, `RESOLVED`.
- **`SlaService`** — calculates deadlines at ticket creation (`applyDeadlines`) and recalculates SLA status after every status transition (`recalculate`). Fixed priority rules:

  | Priority | First response | Resolution |
  |---|---|---|
  | LOW | 24 h | 5 days |
  | MEDIUM | 8 h | 3 days |
  | HIGH | 4 h | 24 h |
  | URGENT | 1 h | 8 h |

- **First-response logic** — first response is considered pending (SLA clock running) only while ticket status is `NEW`, `TRIAGED`, or `ASSIGNED`. Moving to `IN_PROGRESS` or any later status satisfies the first-response SLA. While pending, `firstResponseDueAt` is evaluated alongside `resolutionDueAt`; whichever produces the worse outcome (OVERDUE > DUE_SOON > ON_TRACK) determines the returned status.
- **DUE_SOON window** — either active deadline (first response or resolution) falling within the next 4 hours triggers `DUE_SOON`.
- **WAITING_ON_CLIENT** — ticket status `WAITING_ON_CLIENT` returns `PAUSED_WAITING_ON_CLIENT` regardless of deadlines.
- **RESOLVED / CLOSED** — both return `RESOLVED`.
- **Null deadlines** — migrated tickets with null deadline fields remain `ON_TRACK`; null-safe helpers guard all comparisons.
- **`TicketController` / `TicketService`** — `slaStatus`, `firstResponseDueAt`, and `resolutionDueAt` included in `TicketResponse`; `SlaService.recalculate` called on every status transition.

### Frontend

- **API type** — `TicketResponse` extended with `slaStatus`, `firstResponseDueAt`, `resolutionDueAt`.
- **Ticket list page** — SLA status badge on each row; active due date column (first-response due if first response is still pending, otherwise resolution due); filter chips: All / Due Soon / Overdue / Paused / Resolved; filter state synced to `?sla=` query param for bookmarkable/deep-linkable URLs.
- **Ticket detail page** — SLA status chip and both deadlines displayed beneath the ticket header.
- **Dashboard** — Overdue and Due Soon metric cards; attention list of overdue and due-soon tickets with working deep-links to ticket detail pages.

---

## Verifier findings

### Backend verification (before fix)

- `SlaService.computeStatus` did not evaluate `firstResponseDueAt` when determining DUE_SOON or OVERDUE. A ticket with a missed first-response deadline but a future resolution deadline would incorrectly report `ON_TRACK` or `DUE_SOON` instead of `OVERDUE`.

### Backend fix

- `computeStatus` now conditionally includes `firstResponseDueAt` in both the OVERDUE and DUE_SOON checks while `isFirstResponsePending(status)` is true.
- Tests updated to cover the first-response-overdue scenario independently of the resolution deadline.

### Backend re-verification

- All 72 backend tests pass, 0 failures.

### Frontend verification (before fix)

1. Dashboard "View all overdue" link pointed to `/tickets?sla=overdue`, but `TicketListPage` did not read the `?sla=` query param on mount, so the link opened the full unfiltered list rather than the overdue subset.
2. The active due date column displayed the first-response deadline even after first response was already satisfied (ticket in `IN_PROGRESS` or later); it should switch to the resolution deadline once first response is no longer pending.
3. The single `ButtonGroup` containing all five SLA filter buttons likely overflowed on narrow screens rather than wrapping gracefully.

### Frontend fix

- `TicketListPage` now reads the `?sla=` query param on load so deep-links from the dashboard apply the correct filter immediately.
- Active due date logic corrected: shows `firstResponseDueAt` only while ticket status is `NEW`, `TRIAGED`, or `ASSIGNED`; shows `resolutionDueAt` for `IN_PROGRESS` and later.
- ButtonGroup layout adjusted to handle narrow viewport widths without overflow.

### Frontend re-verification

- All 58 frontend tests pass, 0 failures.
- `npm run build` passes.

---

## Test results

| Suite | Tests | Failures |
|---|---|---|
| Backend (JDK 21, `mvn test`) | 72 | 0 |
| Frontend (`npm test -- --run`) | 58 | 0 |
| Frontend build (`npm run build`) | pass | — |

---

## Runtime verification

Completed by the orchestrator after docs verification.

- Docker stack rebuilt with `POSTGRES_HOST_PORT=55432 docker compose up --build -d`.
- Backend health passed: `GET /api/health` returned `{"status":"UP","service":"clientflow-backend"}`.
- Flyway startup logs validated 4 migrations, migrated schema `public` from version 3 to version 4, and applied `V4__add_sla_status.sql`.
- API smoke test with seeded Acme demo accounts verified:
  - LOW ticket returns `ON_TRACK` with first-response and resolution deadlines.
  - URGENT ticket returns `DUE_SOON` while first response is pending.
  - Moving the urgent ticket to `IN_PROGRESS` satisfies first response and returns `ON_TRACK`.
  - `WAITING_ON_CLIENT` returns `PAUSED_WAITING_ON_CLIENT`.
  - `RESOLVED` returns SLA status `RESOLVED`.
- Dev database overdue fixture verified read-time recalculation: a ticket with a past `first_response_due_at` returned `OVERDUE` on API read even with persisted `sla_status = 'ON_TRACK'`.
- Browser verification as Acme manager verified:
  - Dashboard shows one Overdue card and one Due Soon card with both runtime tickets in the attention list.
  - `View all overdue` opens `/tickets?sla=overdue`, presses the Overdue filter, and hides the due-soon ticket.
  - Due Soon filter opens `/tickets?sla=due_soon`, presses the Due Soon filter, and hides the overdue ticket.
  - At 390 px viewport width, the SLA filter group wraps without horizontal overflow.
  - Ticket detail shows SLA status, First Response Due, Resolution Due, and the existing comments section.
  - Browser console had no errors.

---

## Done criteria

- [x] New tickets receive SLA deadlines based on priority.
- [x] First-response SLA evaluated while ticket is in NEW / TRIAGED / ASSIGNED.
- [x] Moving to IN_PROGRESS or later satisfies first response.
- [x] WAITING_ON_CLIENT pauses SLA (`PAUSED_WAITING_ON_CLIENT`).
- [x] RESOLVED and CLOSED report `RESOLVED`.
- [x] DUE_SOON window is 4 hours for any active deadline.
- [x] Null deadline fields on migrated tickets remain ON_TRACK.
- [x] Frontend ticket list shows SLA badges, active due date, and filter chips.
- [x] Filter chips sync with URL query param.
- [x] Ticket detail shows SLA status and both deadlines.
- [x] Dashboard shows overdue/due-soon cards and an attention list with working deep-links.
- [x] All backend and frontend tests pass.

---

## Not built / future scope

- Customizable per-organization SLA rules (fixed priority rules only for now).
- Scheduled background SLA recalculation job (recalculation currently happens on status transitions and ticket response mapping; a scheduled background job remains future).
- Email notifications for overdue/due-soon events (Capstone 8).
- Audit log entries for SLA status changes (Capstone 9).
- Testcontainers integration tests (Capstone 9).
