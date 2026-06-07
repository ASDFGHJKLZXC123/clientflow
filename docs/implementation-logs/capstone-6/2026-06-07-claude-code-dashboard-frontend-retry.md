# Implementation Log — Capstone 6 Dashboard Frontend Retry

**Date:** 2026-06-07  
**Task:** Fix three known issues in DashboardPage and add activity filter

---

## What was done

### Fix 1 — Null averageResolutionHours
- Updated `DashboardSummary.averageResolutionHours` and `DashboardWorkloadRow.averageResolutionHours` in `apiClient.ts` from `number` to `number | null`.
- Updated `fmtHours()` in `DashboardPage.tsx` to return `'—'` when value is `null` or `undefined`, preventing the erroneous `0m` display.

### Fix 2 — SLA alert link/label accuracy
- Changed the SLA attention Alert action button to use dynamic `to` and label:
  - Overdue only → `/tickets?sla=overdue`, label: "View overdue →"
  - Due today only → `/tickets?sla=due_soon`, label: "View due today →"
  - Both → `/tickets?sla=overdue`, label: "View overdue →"
- Reuses the existing `due_soon` SLA param already supported by `TicketListPage`.

### Fix 3 — Activity SLA filter (Capstone 6 filters/search requirement)
- Added `activitySlaFilter` state (`'all' | 'overdue' | 'due_soon'`) to `DashboardPage`.
- Added three filter buttons (All / Overdue / Due Soon) above the recent activity table.
- Activity rows are filtered client-side using the selected SLA status before rendering.
- Empty state message adapts: "No recent activity." vs. "No tickets matching this filter."

---

## Files changed

- `frontend/src/services/apiClient.ts` — two `number` → `number | null` for averageResolutionHours
- `frontend/src/pages/DashboardPage.tsx` — fmtHours null guard, SLA alert link fix, activity filter UI
- `frontend/src/pages/DashboardPage.test.tsx` — added test cases for all three fixes (8 new tests)

---

## Verification commands run

```
npm test -- --run
npm run build
```

## Successful checks

- All 67 tests pass (10 test files)
- TypeScript compilation: no errors
- Vite production build: success

## Failed checks

None.

## Known risks

- Chunk size warning (500 kB+ bundle) is pre-existing and unrelated to this change.

## Final status

**COMPLETE**
