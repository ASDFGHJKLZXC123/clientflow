# ClientFlow Demo Script (approx. 3 minutes)

This script walks a recruiter through the running local stack in about three
minutes. Start with `docker compose up --build` and wait for the backend health
endpoint to return 200 at http://localhost:8080/api/health.

All demo accounts use password `Password123!`. They are seeded by the Flyway
migration `V2__seed_demo_accounts.sql` and are throwaway portfolio credentials.

---

## Seeded Accounts

| Role            | Email                    | Organization       |
|-----------------|--------------------------|--------------------|
| Platform Admin  | admin@clientflow.local   | ClientFlow Platform|
| Company Manager | manager@acme.test        | Acme Consulting    |
| Staff           | staff@acme.test          | Acme Consulting    |
| Client          | client@acme.test         | Acme Consulting    |

A second org (Globex Support) is also seeded: manager@globex.test,
staff@globex.test, client@globex.test -- same password. Use them to show org
isolation if time permits.

---

## Step 1 -- Dashboard (30 s)

Sign in as `manager@acme.test`.

URL: http://localhost:5173/login

The login page has one-click fill buttons for each demo account.

After login, land on http://localhost:5173/dashboard.

Point out:
- Metric cards: Open, Overdue, Due Today, Waiting on Client, Resolved This Week.
- Staff workload table showing open/overdue counts per assignee.
- Recent activity feed with SLA status column.
- SLA alert banner (appears when overdue or due-soon tickets exist).

---

## Step 2 -- Create a Ticket (20 s)

Sign in as `client@acme.test`.

URL: http://localhost:5173/tickets/new

Fill in Title, Description, Category, Priority. Submit.

Confirm the new ticket appears at http://localhost:5173/tickets with status NEW
and an SLA due date stamped by priority.

---

## Step 3 -- Manager Assign and Update (20 s)

Sign in as `manager@acme.test`.

Open the ticket at http://localhost:5173/tickets (click the row).

Use the Assign control to assign it to staff@acme.test. Status changes to
ASSIGNED.

Use the Status control to advance to IN_PROGRESS. Confirm the transition is
accepted.

Attempt an invalid transition (e.g. set status back to NEW via the API) to show
the 400 rejection:

  POST http://localhost:8080/api/tickets/{id}/status
  Body: { "status": "NEW" }
  Expect: 400 Bad Request

---

## Step 4 -- Staff Internal vs Client-Visible Comment (20 s)

Sign in as `staff@acme.test`.

Open the same ticket. Scroll to the comment thread.

Post an INTERNAL note: "Internal: checking SLA deadline."
Post a CLIENT_VISIBLE comment: "We are actively investigating this."

Confirm both appear with their visibility badges.

---

## Step 5 -- Client Privacy Check (20 s)

Sign in as `client@acme.test`.

Open the same ticket. Scroll to the comment thread.

Confirm only the CLIENT_VISIBLE comment is shown. The INTERNAL note must not
appear. This is enforced at the backend -- not just hidden in the UI.

API-level check:
  POST http://localhost:8080/api/tickets/{id}/comments
  Body: { "body": "test", "visibility": "INTERNAL" }  (as client bearer token)
  Expect: 403 Forbidden

---

## Step 6 -- Weekly Report (20 s)

Sign in as `manager@acme.test`.

URL: http://localhost:5173/reports/weekly

Select client "Acme Client". Set a date range covering the current week. Click
Generate Weekly Report.

Point out:
- Markdown preview with sections: Resolved This Week, In Progress, Blocked,
  Waiting on Client, Next Steps.
- Next Steps are sourced from CLIENT_VISIBLE comments only -- internal notes
  are never included.
- Report history table at the bottom.
- Copy and Download Markdown buttons.

Sign in as `client@acme.test` and confirm /reports/weekly is not accessible
(redirected away, 403 from the API).

---

## Step 7 -- Notifications (15 s)

Sign in as `manager@acme.test`.

URL: http://localhost:5173/notifications

Show the notification job history table: event type (NEW_TICKET_SUBMITTED,
TICKET_ASSIGNED, etc.), status (SENT after the worker fires), ticket id, and
timestamps.

Note: there is no real email delivery. The NotificationWorker simulates delivery
by marking PENDING jobs SENT. Local proof is the SENT status visible here.

Sign in as `client@acme.test` and confirm /notifications is not accessible
(redirected to /dashboard, nav item hidden).

---

## Step 8 -- Attachment Metadata (15 s)

Sign in as `manager@acme.test`. Open any ticket.

Scroll to the Attachments section. Fill in the metadata form:
- fileName: report.pdf
- contentType: application/pdf
- sizeBytes: 2048
- storagePath: uploads/acme/report.pdf

Submit and confirm the record appears in the list.

Note: this is metadata only -- no binary file is uploaded or stored.

Sign in as `admin@clientflow.local` and open any ticket. Confirm the Attachments
list is visible but no create form is shown (PLATFORM_ADMIN cannot create
attachment records).

---

## Wrap-Up (10 s)

- Backend: Spring Boot (Java 21), Spring Security + JWT, PostgreSQL, Flyway.
- Frontend: React, Vite, TypeScript, Material UI, React Router.
- DevOps: Docker Compose, GitHub Actions CI.
- Test coverage: 126 backend tests, 105 frontend unit tests, 5 Playwright E2E
  tests covering login, ticket creation, manager assignment, staff
  internal/client-visible comments, client privacy, and weekly report generation.
- Live cloud deployment is not yet implemented. See docs/deployment.md.
