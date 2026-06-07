# Capstone 8 — Notifications and File Attachment Metadata

**Date:** 2026-06-07  
**Scope:** Backend and frontend implementation of notification job history and
file attachment metadata. No real email delivery; no binary file storage.

---

## Role: Backend Claude (Implementer)

**What was done:**

- Wrote Flyway `V7__add_notifications_and_attachments.sql` creating
  `notification_jobs` and `attachments` tables.
- Implemented the Notification domain (`NotificationJob` entity,
  `NotificationEventType` enum, `NotificationStatus` enum,
  `NotificationJobRepository`, `NotificationService`,
  `NotificationController`, `NotificationWorker`).
- Added event hooks in `TicketService` (`NEW_TICKET_SUBMITTED`,
  `TICKET_ASSIGNED`, `TICKET_RESOLVED`), `CommentService`
  (`CLIENT_COMMENT_ADDED` — only for `CLIENT_USER`-authored `CLIENT_VISIBLE`
  comments; recipient is assignee if present), and `WeeklyReportService`
  (`WEEKLY_REPORT_GENERATED`).
- `NotificationWorker` simulates delivery by marking `PENDING` → `SENT` on
  schedule and scans for overdue tickets, deduplicating `TICKET_OVERDUE` per
  ticket at the application level.
- Implemented the Attachment domain (`Attachment` entity,
  `AttachmentRepository`, `AttachmentService`, `AttachmentController`) for
  `POST /api/tickets/{id}/attachments` and `GET /api/tickets/{id}/attachments`.
- Test profile disables scheduling; tests call worker and scanner directly.

**Files changed (backend):**

- `db/migration/V7__add_notifications_and_attachments.sql` (new)
- `notifications/NotificationJob.java` (new)
- `notifications/NotificationEventType.java` (new)
- `notifications/NotificationStatus.java` (new)
- `notifications/NotificationJobRepository.java` (new)
- `notifications/NotificationService.java` (new)
- `notifications/NotificationController.java` (new)
- `notifications/NotificationWorker.java` (new)
- `tickets/TicketService.java` (modified — added notification hooks)
- `tickets/CommentService.java` (modified — added `CLIENT_COMMENT_ADDED` hook)
- `reports/WeeklyReportService.java` (modified — added `WEEKLY_REPORT_GENERATED` hook)
- `attachments/Attachment.java` (new)
- `attachments/AttachmentRepository.java` (new)
- `attachments/AttachmentService.java` (new)
- `attachments/AttachmentController.java` (new)
- Test classes for all new domains (new)

**Verification commands run:**

```bash
env JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home mvn test
```

**Result:** 123 tests, 0 failures, 0 errors.

**Known residual caveats:**

- `NotificationWorker` overdue scanner calls `Instant.now()` directly instead of
  using an injected `Clock`, making it harder to unit-test with controlled time.
- Overdue deduplication is application-level (checks for existing job before
  inserting) — there is no database-level unique constraint preventing duplicate
  `TICKET_OVERDUE` jobs under concurrent workers.

---

## Role: Backend Verifier — Poincare

**What was reviewed:** Full backend implementation of Capstone 8 before and
after Claude's fixes.

**Initial findings (first pass):**

1. No `TICKET_OVERDUE` event producer existed — the event type was defined but
   never emitted.
2. `CLIENT_COMMENT_ADDED` semantics were too loose: any comment by any role
   triggered the event rather than only `CLIENT_USER`-authored `CLIENT_VISIBLE`
   comments.

**Actions taken by Claude (based on findings):** Added the overdue scanner in
`NotificationWorker`; tightened `CLIENT_COMMENT_ADDED` hook in `CommentService`
to fire only for `CLIENT_USER` authors posting `CLIENT_VISIBLE` comments.

**Focused re-check result:** Both issues resolved. Tests pass 123/123. Residual
caveats noted: application-level-only overdue dedupe; `Instant.now()` not
injected as a `Clock`. These are acceptable for Capstone scope.

**Verified checks:**

- `GET /api/notifications` returns `403` for `CLIENT_USER`.
- `COMPANY_MANAGER` and `STAFF` see own-org jobs only.
- `PLATFORM_ADMIN` sees all-org jobs.
- `POST /api/tickets/{id}/attachments` returns `403` for `PLATFORM_ADMIN`.
- `CLIENT_USER` can create and list attachment metadata on own tickets.
- All 123 backend tests pass.

**Final status:** Accepted with residual caveats documented above.

---

## Role: Frontend Claude (Implementer)

**What was done:**

- Extended `apiClient` with attachment and notification TypeScript types and
  API methods (`listAttachments`, `createAttachment`, `listNotifications`).
- Added Attachments section to `TicketDetailPage`: renders list of attachment
  metadata records; includes create form (fileName, contentType, sizeBytes,
  storagePath); form hidden for `PLATFORM_ADMIN`; validation requires non-blank
  string fields and positive `sizeBytes`; string fields trimmed before submit.
- Added `NotificationsPage` at `/notifications`: lists notification job history
  (event type, status, created/updated timestamps, ticket id when present,
  report id when present, payload when present); route and nav item restricted
  to `PLATFORM_ADMIN`, `COMPANY_MANAGER`, `STAFF`; direct navigation as
  `CLIENT_USER` bounces to `/dashboard`.
- Added Notifications nav link gated by role.

**Files changed (frontend):**

- `frontend/src/services/apiClient.ts` (modified)
- `src/pages/TicketDetailPage.tsx` (modified)
- `src/pages/NotificationsPage.tsx` (new)
- `src/App.tsx` (modified — route and nav changes)
- Test files for new surfaces (new/modified)

**Verification commands run:**

```bash
npm test -- --run
npm run build
```

**Results:** 105 tests in 12 files, 0 failures. Build passed with existing Vite
chunk-size warning only (no new warnings).

**Known residual caveats:** None beyond those noted in the backend.

---

## Role: Frontend Verifier — Leibniz

**What was reviewed:** Full frontend implementation of Capstone 8 before and
after Claude's fixes.

**Initial findings (first pass):**

1. Attachment create form could submit an invalid payload if `sizeBytes` was zero
   or negative — frontend validation did not enforce a positive bound.
2. Test coverage for notification route gating for `CLIENT_USER` was missing.

**Actions taken by Claude (based on findings):** Added `sizeBytes > 0` guard to
the form validator; added test asserting `CLIENT_USER` is redirected from
`/notifications` to `/dashboard`.

**Focused re-check result:** Both issues resolved. 105 tests pass. Build clean.

**Verified checks:**

- Notifications nav item absent for `CLIENT_USER`.
- `/notifications` route redirects `CLIENT_USER` to `/dashboard`.
- Attachment create form hidden for `PLATFORM_ADMIN`.
- Attachment form rejects blank `fileName`, blank `contentType`, blank
  `storagePath`, and non-positive `sizeBytes`.
- String fields trimmed before API call.

**Final status:** Accepted.

---

## Role: Runtime Orchestration

**What was done:**

- Rebuilt Docker stack: `env POSTGRES_HOST_PORT=55432 docker compose up -d --build`.
- Flyway validated 7 migrations and applied V7: "add notifications and
  attachments".
- API smoke test sequence:
  - Created ticket `55229745-3c21-412c-a1a9-faa485ee1314` — `201 Created`.
  - Assigned ticket — `200 OK`.
  - Added client comment (`CLIENT_VISIBLE`, author = `client@acme.test`) — `201 Created`.
  - Created attachment metadata record — `201 Created`.
  - Listed attachments as client — `200 OK`.
  - Listed attachments as manager — `200 OK`.
  - Attempted `POST /api/tickets/{id}/attachments` as `PLATFORM_ADMIN` — `403 Forbidden`.
  - Listed notifications as manager — `200 OK` (records present).
  - Listed notifications as client — `403 Forbidden`.
- Notification events verified in job history: `NEW_TICKET_SUBMITTED`,
  `TICKET_ASSIGNED`, `CLIENT_COMMENT_ADDED`. `TICKET_OVERDUE` visible in browser
  notification history from scanner run.
- Browser runtime:
  - Company Manager login → `/notifications` shows Notifications nav and
    notification records with `status: SENT`.
  - Ticket detail shows Attachments list and create form; submitted
    metadata-only attachment `ui-1780835669157.log` — appeared in list.
  - Client login → `/notifications` redirected to `/dashboard`; Notifications
    nav absent.

**Final status:** All runtime checks passed.

---

## Role: Product/Docs Claude

**What was done:**

- Updated `README.md` from Capstone 7 to Capstone 8 current status. Removed
  "notifications and file attachments are planned future goals" wording. Added
  implemented bullets for backend notifications, backend attachment metadata,
  frontend notifications, and frontend attachment metadata with explicit caveats
  (no real email, no binary storage). Updated test counts (123 backend, 105
  frontend). Added `/notifications` and Attachments to Quick Start links.
- Updated `docs/api.md` from Capstone 7 to Capstone 8. Added Notification
  endpoints section (`GET /api/notifications`) and Attachment metadata endpoints
  section (`POST` and `GET /api/tickets/{id}/attachments`) with request/response
  shapes, permission tables, and metadata-only caveat. Removed
  notifications/file attachments from Planned section; retained public
  self-registration, real email delivery, binary file storage, and audit logs
  as planned.
- Updated `docs/architecture.md` from Capstone 7 to Capstone 8. Added V7
  migration to Database component. Added Notification Domain section (entity,
  enums, worker, hooks, controller). Added Attachment Metadata Domain section.
  Added Frontend Attachment and Notifications Surfaces section. Updated Not
  Built Yet to remove notifications/file attachments; retained real email
  delivery, binary file storage, audit logs, Testcontainers, deployment
  hardening.
- Updated `docs/local-setup.md`. Removed "Notification and file attachment
  features are not yet implemented" note. Added Notification job history smoke
  test section (explaining no Mailpit, simulation-only proof). Added Attachment
  metadata smoke test section.
- Created `docs/capstone-logs/capstone-8-notifications-attachments.md` (this
  file).

**Accuracy constraints honored:**

- No claim of real email delivery, Mailpit, Redis, queue infrastructure, binary
  upload, binary download, or actual file storage.
- No claim that `CLIENT_USER` can view notification history.
- No claim that `PLATFORM_ADMIN` can create attachments.
- No claim that notification `payload` is JSON.
- No claim that overdue dedupe is DB-enforced.

**Files changed:**

- `README.md`
- `docs/api.md`
- `docs/architecture.md`
- `docs/local-setup.md`
- `docs/capstone-logs/capstone-8-notifications-attachments.md` (this file, new)

**Final status:** Complete.

---

## Role: Product/Docs Verifier — Kuhn

**What was reviewed:** All documentation artifacts produced by Product/Docs Claude
for Capstone 8 (`docs/api.md`, `docs/architecture.md`, `README.md`,
`docs/local-setup.md`, this log).

**Initial findings (first pass):**

1. `docs/api.md` notification response shape used `recipientEmail` — the actual
   schema columns are `recipient_id` and `report_id`; no email address is stored
   or exposed.
2. `docs/architecture.md` `notification_jobs` table listed `recipient_email` and
   omitted `recipient_id` and `report_id`.
3. `README.md`, `docs/architecture.md`, and this log described the Notifications
   UI as displaying the recipient — the page displays event type, status,
   timestamps, ticket id, report id, and payload; it does not surface a recipient
   identity.
4. This log listed stale frontend API method names (`getAttachments`,
   `getNotifications`) and a stale module path (`src/api/apiClient.ts`); the
   actual names are `listAttachments`, `createAttachment`, `listNotifications`
   and the path is `frontend/src/services/apiClient.ts`.

**Actions taken by Claude (based on findings):**

- `docs/api.md`: replaced `recipientEmail` with `recipientId` / `reportId` in
  the notification response shape.
- `docs/architecture.md`: corrected `notification_jobs` schema columns to
  `recipient_id` and `report_id`; removed `recipient_email`.
- `README.md`, `docs/architecture.md`, and this log: updated Notifications UI
  description to list event type, status, created/updated timestamps, ticket id,
  report id, and payload — no recipient display claimed.
- This log: corrected frontend API method names to `listAttachments`,
  `createAttachment`, `listNotifications` and path to
  `frontend/src/services/apiClient.ts`.

**Focused re-check result:** No blocking or material documentation issues remain.
All accuracy constraints honored: no real email delivery, Mailpit, Redis, binary
storage, recipient email display, or DB-enforced overdue dedupe claimed anywhere.

**Final status:** Accepted.
