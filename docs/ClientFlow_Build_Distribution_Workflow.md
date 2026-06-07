# ClientFlow — Build Distribution + Build-and-Revise Workflow

## Purpose

This document turns the ClientFlow building plan into an execution workflow.

Use it to break the project into manageable capstones, distribute tasks under each capstone, and revise the plan as you build without losing the core project direction.

**Project:** ClientFlow — Production Client Operations Portal  
**Goal:** Build a resume-ready full-stack productivity platform with auth, roles, tickets, SLA tracking, dashboards, weekly reports, tests, Docker, CI/CD, and strong documentation.

---

## Core Rule

Use this rule throughout the project:

> **Stick to the core MVP. Revise the implementation details.**

The building plan is the roadmap, not a fixed contract. The purpose is to finish a strong, demoable, production-style project. You should revise the plan when you discover a better design, a simpler implementation, a bug, a time constraint, or a stronger resume angle.

---

## Protected Core Scope

Do **not** remove these from the final project unless there is a serious technical reason.

These features are what make ClientFlow valuable:

- Role-based authentication
- Organization/client data isolation
- Ticket workflow/state machine
- Internal notes vs client-visible comments
- SLA tracking
- Manager/staff dashboard
- Weekly client report generator
- Tests
- Docker Compose
- GitHub Actions CI
- Strong README
- Debugging notes

These are the resume-critical features.

---

## Flexible Implementation Scope

You may revise these while building:

- Exact UI layout
- Frontend framework choice: React/Vite vs Next.js
- Component library: Material UI, Tailwind, shadcn/ui, etc.
- Exact database field names
- API response shape
- Dashboard chart types
- Email implementation: real provider vs local Mailpit simulation
- File uploads: metadata-only, local storage, or S3-style design
- Deployment platform
- Test organization
- Exact milestone order, as long as the MVP stays intact

These details matter, but they should not block progress.

---

## Build-and-Revise Workflow

Use this loop for every capstone:

```txt
Plan capstone
↓
Break into small tasks
↓
Build one vertical workflow
↓
Test the workflow
↓
Document the workflow
↓
Review what changed
↓
Revise the plan if needed
↓
Move to the next capstone
```

Do not wait until the end to test, document, or revise.

---

## Task Distribution Rule

For each capstone, distribute work like this:

```txt
70% build feature
20% test feature
10% document feature
```

Do not build all backend first, then all frontend, then all tests. That usually creates integration problems.

Instead, build vertical slices.

Example:

```txt
Feature: Client creates a ticket

Backend:
- POST /api/tickets
- Validate request
- Save ticket to PostgreSQL

Frontend:
- Create ticket form
- Submit request
- Show success/error message

Testing:
- API test
- Form validation test
- Permission test

Docs:
- Add API example
- Add screenshot
- Update README feature list
```

This gives you a working product after each capstone.

---

## Recommended GitHub Labels

Use GitHub Issues or a local task board with these labels:

```txt
backend
frontend
database
testing
devops
docs
bug
enhancement
security
priority-high
priority-medium
priority-low
blocked
revision-needed
resume-critical
```

Use `resume-critical` for tasks that directly improve the project’s job-application value.

---

## Recommended Branch Naming

```txt
feature/auth-roles
feature/ticket-workflow
feature/sla-tracking
feature/weekly-reports
feature/dashboard
feature/notifications
feature/attachments
fix/permission-isolation
fix/report-internal-note-leak
chore/docker-compose
chore/github-actions
```

---

## Issue Template

Use this structure for each task:

```md
## Task
Build ticket creation workflow.

## Why This Matters
This is the first complete client request workflow and proves the core productivity value of ClientFlow.

## Scope
- Add POST /api/tickets
- Add ticket database migration
- Add create ticket form
- Show success/error state
- Add backend test
- Update README API example

## Out of Scope
- File attachments
- Email notifications
- AI summarization

## Done When
- Client can create a ticket from the UI
- Ticket appears in the staff ticket list
- Invalid input returns a clear error
- Test passes locally and in CI
- README has a short usage example

## Revision Notes
Write any change from the original plan here.
```

---

## Pull Request Checklist

Use this before merging each feature:

```md
## PR Checklist

- [ ] Feature works from UI to database
- [ ] Backend validation is included
- [ ] Permission rules are checked
- [ ] Error states are handled
- [ ] At least one useful test is added
- [ ] Docker/local setup still works
- [ ] README or docs updated if behavior changed
- [ ] No secrets committed
- [ ] Revision notes added if plan changed
```

---

# Capstone 1 — Project Foundation

## Goal

Make the project easy to run, understand, and extend.

The project should feel like a serious product repository, not a random class assignment.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Clean Spring Boot structure, confirm PostgreSQL connection, confirm Flyway migrations, add health endpoint |
| Frontend | Confirm React/TypeScript app runs, clean layout structure, set up routing, create API client wrapper |
| Database | Create or verify base schema for users, organizations, tickets |
| DevOps | Docker Compose for backend, frontend, PostgreSQL, Redis, Mailpit if used |
| Testing | Confirm backend test command works, confirm frontend test command works |
| Docs | README intro, local setup guide, `.env.example`, demo account section placeholder |

## Vertical Slice

```txt
Developer clones repo
↓
Runs docker compose up --build
↓
Backend starts
↓
Frontend starts
↓
Database starts
↓
Health check works
```

## Done When

- `docker compose up --build` starts the local stack.
- Backend API is reachable.
- Frontend is reachable.
- Database connection works.
- README has local setup steps.
- `.env.example` exists.

## Build-and-Revise Checkpoint

Ask:

```txt
Is the current project structure easy for a reviewer to understand?
Is Docker Compose too complex?
Can I reduce setup steps?
Does the README explain how to run the app in under 5 minutes?
```

## Possible Revisions

Acceptable revisions:

- Keep React/Vite instead of switching to Next.js.
- Use Material UI first and redesign later.
- Use Mailpit later instead of adding it immediately.
- Delay Redis until notifications are built.

Do not revise away:

- Docker Compose
- PostgreSQL
- README setup instructions

---

# Capstone 2 — Authentication, Roles, and Organization Isolation

## Goal

Prove production-style access control.

Users should log in as manager, staff, or client. Each user should only access data they are allowed to see.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | JWT login/register, password hashing, role-based authorization, current-user endpoint |
| Database | `users`, `organizations`, user role fields, user status fields |
| Frontend | Login page, protected routes, role-based navigation/sidebar |
| Testing | Login success/failure tests, role access tests, organization isolation tests |
| Docs | Demo accounts, auth flow explanation, role table |

## Vertical Slice

```txt
User logs in
↓
Backend returns JWT/session info
↓
Frontend stores auth state safely
↓
User sees role-specific dashboard
↓
User cannot access unauthorized route
```

## Done When

- Manager, staff, and client demo accounts exist.
- A client cannot access staff/admin pages.
- A staff user cannot access another organization’s data.
- Auth errors return clear API messages.
- README includes demo login credentials.

## Build-and-Revise Checkpoint

Ask:

```txt
Is the auth flow simple enough to finish?
Are role checks enforced on the backend, not only the frontend?
Can I explain the permission model clearly in the README?
```

## Possible Revisions

Acceptable revisions:

- Use seeded demo users instead of full registration flow.
- Add invitation flow later.
- Keep JWT simple before adding refresh tokens.

Do not revise away:

- Role-based backend authorization
- Organization-level data isolation
- Demo accounts

---

# Capstone 3 — Ticket Workflow and State Machine

## Goal

Build the core workflow of ClientFlow.

A client should create a ticket. Staff should triage, assign, and update the ticket. Invalid status changes should be rejected.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Ticket CRUD, status transition API, ticket state machine, validation, assignment endpoint |
| Database | `tickets` table with status, priority, category, assignee, client, organization |
| Frontend | Ticket list, ticket detail page, create ticket form, status badge, assignment control |
| Testing | Create ticket test, invalid status transition test, assignment test, permission test |
| Docs | Ticket lifecycle diagram, API examples |

## Recommended Status Flow

```txt
NEW
↓
TRIAGED
↓
ASSIGNED
↓
IN_PROGRESS
↓
READY_FOR_REVIEW
↓
RESOLVED
↓
CLOSED
```

Additional branches:

```txt
IN_PROGRESS → BLOCKED
IN_PROGRESS → WAITING_ON_CLIENT
BLOCKED → IN_PROGRESS
WAITING_ON_CLIENT → IN_PROGRESS
```

## Vertical Slice

```txt
Client creates ticket
↓
Manager sees new ticket
↓
Manager assigns ticket to staff
↓
Staff changes status to IN_PROGRESS
↓
Client sees public ticket status
```

## Done When (Capstone 3 — complete and verified 2026-06-07)

- [x] Ticket creation works from UI to database.
- [x] Status transitions go through a state machine.
- [x] Invalid transitions return `400 Bad Request`.
- [x] Client can only see their organization’s tickets.
- [x] Staff can update assigned tickets.
- [x] Tests cover valid and invalid transitions.

Internal notes and client-visible comments were deferred to Capstone 4.

See `docs/capstone-logs/capstone-3-ticket-workflow.md`.

## Build-and-Revise Checkpoint

Ask:

```txt
Is the ticket lifecycle too complicated?
Can I demo the workflow in under 2 minutes?
Are status transitions enforced in one backend service instead of scattered code?
```

## Possible Revisions

Acceptable revisions:

- Start with fewer statuses and add more later.
- Delay advanced filters until dashboard capstone.
- Use a simple assignment dropdown before building workload-based assignment.

Do not revise away:

- Ticket creation
- Status lifecycle
- Invalid transition validation
- Role/organization permission checks

---

# Capstone 4 — Comments, Internal Notes, and Client Visibility

## Goal

Show client-facing readiness and privacy-aware workflow design.

Staff should write internal notes that clients cannot see. Staff can also write client-visible comments.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Comments API, visibility rules, query filtering based on role |
| Database | `ticket_comments` table with `visibility` field |
| Frontend | Comment thread, internal note composer, client-visible comment composer |
| Testing | Client cannot see internal notes, staff can see both, report excludes internal notes |
| Docs | Privacy rule explanation, example screenshot |

## Visibility Types

```txt
INTERNAL
CLIENT_VISIBLE
```

## Vertical Slice

```txt
Staff opens ticket
↓
Staff adds internal note
↓
Staff adds client-visible update
↓
Client opens ticket
↓
Client only sees client-visible update
```

## Done When (Capstone 4 — complete and verified 2026-06-07)

- [x] Internal notes are hidden from client users (backend-enforced filtering).
- [x] Client-visible comments are visible to both staff and clients.
- [x] Backend filters visibility correctly before building the response.
- [x] Frontend does not rely on hiding data that the backend already returned incorrectly.
- [x] `CLIENT_USER` cannot create `INTERNAL` comments (returns `403`).
- [x] `PLATFORM_ADMIN` cannot create any comment (returns `403`).
- [x] Blank body and invalid visibility value return `400`.
- [x] Tests pass: 45 backend, 37 frontend.

See `docs/capstone-logs/capstone-4-comments-internal-notes.md`.

## Build-and-Revise Checkpoint

Ask:

```txt
Is visibility enforced in the backend query/service layer?
Could a client expose internal notes by changing the URL or API call?
Does the UI make the visibility difference clear?
```

## Possible Revisions

Acceptable revisions:

- Use simple tabs: Internal Notes / Client Updates.
- Use badges instead of separate comment boxes.
- Delay rich text editing.

Do not revise away:

- Internal note privacy
- Client-visible comment workflow
- Backend visibility filtering

---

# Capstone 5 — SLA Tracking and Priority Rules

## Goal

Make the project more than a CRUD ticket app.

The app should automatically calculate deadlines and show which tickets need attention.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | SLA calculation service, overdue detection, priority rules, waiting-on-client pause logic |
| Database | SLA fields on ticket: first response due, resolution due, SLA status |
| Frontend | SLA badges, due-soon filter, overdue filter, dashboard cards |
| Testing | SLA calculation tests, overdue tests, waiting-on-client pause tests |
| Docs | SLA business rules and examples |

## Suggested SLA Statuses

```txt
ON_TRACK
DUE_SOON
OVERDUE
PAUSED_WAITING_ON_CLIENT
RESOLVED
```

## Vertical Slice

```txt
Client creates ticket
↓
Backend calculates SLA deadline
↓
Ticket appears with SLA badge
↓
Overdue ticket appears in dashboard/filter
```

## Done When (Capstone 5 — complete and verified 2026-06-07)

- [x] New tickets receive SLA deadlines based on fixed priority rules.
- [x] First-response SLA evaluated while ticket is in NEW/TRIAGED/ASSIGNED.
- [x] Overdue and due-soon status detected (4-hour window for any active deadline).
- [x] WAITING_ON_CLIENT pauses SLA; RESOLVED/CLOSED report RESOLVED.
- [x] Dashboard shows overdue and due-soon tickets with working deep-links.
- [x] Filter chips on ticket list sync with `?sla=` query param.
- [x] Tests pass: 72 backend, 58 frontend. `npm run build` passes.

See `docs/capstone-logs/capstone-5-sla-tracking.md`.

## Build-and-Revise Checkpoint

Ask:

```txt
Are SLA rules easy to explain?
Do the rules match real business workflows?
Does this improve productivity clearly enough for the README/resume?
```

## Possible Revisions

Acceptable revisions:

- Start with fixed SLA rules by priority.
- Add customizable SLA settings later.
- Use backend calculation on request first, scheduled recalculation later.

Do not revise away:

- SLA deadline fields
- Overdue detection
- Dashboard visibility

---

# Capstone 6 — Dashboard and Workload View

## Goal

Make the project visually strong and manager-friendly.

A manager should understand team workload and urgent work quickly.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Dashboard summary API, workload API, recent activity API |
| Frontend | Metric cards, workload table, SLA summary, recent activity feed, filters/search |
| Database | Optimize queries if needed; add indexes if useful |
| Testing | Dashboard API tests, frontend render tests |
| Docs | Add screenshots and dashboard explanation |

## Dashboard Metrics

Recommended cards:

```txt
Open Tickets
Overdue Tickets
Due Today
Waiting on Client
Resolved This Week
Average Resolution Time
```

## Workload Table

| Staff | Open Tickets | High Priority | Overdue | Avg Resolution Time |
|---|---:|---:|---:|---:|
| Alice | 8 | 2 | 1 | 2.3 days |
| Bob | 4 | 0 | 0 | 1.6 days |
| Chris | 12 | 4 | 3 | 4.1 days |

## Vertical Slice

```txt
Manager logs in
↓
Dashboard loads summary cards
↓
Manager sees overdue tickets
↓
Manager sees staff workload
↓
Manager opens a ticket from the dashboard
```

## Done When

- Dashboard data comes from real backend APIs.
- Manager can identify urgent tickets quickly.
- Staff workload is visible.
- Empty/loading/error states exist.
- README includes at least one dashboard screenshot.

## Build-and-Revise Checkpoint

Ask:

```txt
Can a recruiter understand the app value from the dashboard screenshot?
Are there too many charts?
Is the dashboard based on real data or fake frontend-only data?
```

## Possible Revisions

Acceptable revisions:

- Use tables and metric cards instead of complex charts.
- Add charts later if time allows.
- Reduce dashboard scope if backend features are not stable yet.

Do not revise away:

- Manager summary
- Workload view
- Real backend data

---

# Capstone 7 — Weekly Client Report Generator

## Goal

Add a strong productivity feature that saves manual reporting time.

The manager should generate a client-facing weekly report based on ticket activity.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Weekly report generation service, report storage, report retrieval API |
| Database | `weekly_reports` table |
| Frontend | Generate report button, report preview page, copy/export option |
| Testing | Report generation tests, internal-note exclusion test |
| Docs | Example generated report in README/docs |

## Report Should Include

```txt
Resolved This Week
In Progress
Blocked
Waiting on Client
Next Steps
```

## Example Output

```md
# Weekly Status Report — Acme Corp

## Resolved This Week
- Fixed login issue affecting admin users.
- Updated billing export format.

## In Progress
- Building dashboard filter feature.
- Reviewing onboarding form feedback.

## Blocked
- API integration blocked because client credentials are missing.

## Next Steps
- Client to provide API credentials.
- Team to finish dashboard filter by Friday.
```

## Vertical Slice

```txt
Manager selects client and date range
↓
Manager clicks Generate Weekly Report
↓
Backend collects ticket activity
↓
Backend excludes internal notes
↓
Frontend shows report preview
```

## Done When

- Weekly reports can be generated and saved.
- Reports only include client-visible updates.
- Manager can preview the report.
- Test proves internal notes are excluded.
- README includes example report output.

## Build-and-Revise Checkpoint

Ask:

```txt
Does the report actually save time for a manager?
Is the report readable for a client?
Does the report accidentally expose internal notes?
```

## Possible Revisions

Acceptable revisions:

- Generate Markdown first instead of PDF.
- Add PDF/export later.
- Add AI summarization later only after rule-based report works.

Do not revise away:

- Report generation
- Client-visible filtering
- Saved report history

---

# Capstone 8 — Notifications and Attachments

## Goal

Show production-style async work and client support workflows.

The app should create notification jobs for important events and support file attachment metadata.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Notification job table, scheduled worker, event-to-notification logic, file metadata API |
| Database | `notification_jobs`, `attachments` |
| Frontend | Attachment list, upload metadata UI, notification status indicator if useful |
| DevOps | Mailpit for local email testing, optional Redis if needed |
| Testing | Notification job created on ticket assignment, attachment metadata saved correctly |
| Docs | Local email testing guide, attachment storage design note |

## Notification Events

```txt
New ticket submitted
Ticket assigned
Client comment added
Ticket overdue
Ticket resolved
Weekly report generated
```

## Attachment Metadata

```txt
file_name
content_type
size_bytes
uploaded_by_id
ticket_id
storage_path
created_at
```

## Vertical Slice

```txt
Manager assigns ticket
↓
Backend creates notification job
↓
Worker processes/simulates email
↓
Mailpit shows local email
```

Second vertical slice:

```txt
Client uploads attachment metadata
↓
Attachment appears on ticket detail page
↓
Staff can view attachment metadata
```

## Done When

- Notification jobs are created for key events.
- Local email simulation works or notification job history is visible.
- Attachment metadata is saved and shown in the UI.
- README explains local email/file setup.
- Tests cover at least one notification event.

## Build-and-Revise Checkpoint

Ask:

```txt
Is real email worth the complexity right now?
Can Mailpit prove the concept well enough?
Should file upload be metadata-only for MVP?
```

## Possible Revisions

Acceptable revisions:

- Use Mailpit instead of real email provider.
- Store file metadata first and add real file upload later.
- Use scheduled polling worker before Redis queue.

Do not revise away:

- Notification job design
- Event-driven notification creation
- Attachment metadata support

---

# Capstone 9 — Testing, CI, Deployment, and Final Polish

## Goal

Make the project resume-ready and GitHub-ready.

At this stage, stop adding major features. Focus on reliability, documentation, screenshots, and demo quality.

## Task Distribution

| Area | Tasks |
|---|---|
| Backend | Unit tests, integration tests, Testcontainers tests, error handling cleanup |
| Frontend | Component tests, Playwright E2E tests, loading/error states |
| DevOps | GitHub Actions CI, Docker image build, deployment guide |
| Docs | Final README, architecture diagram, screenshots, debugging notes, demo script |
| Deployment | Live deployment if possible, or strong local/deployment documentation |

## Required Tests

Backend:

```txt
Auth/login test
Organization isolation test
Ticket creation test
Invalid status transition test
Internal note privacy test
SLA overdue test
Weekly report generation test
Notification job creation test
```

Frontend/E2E:

```txt
Client logs in and creates ticket
Staff logs in and updates ticket
Client sees public update
Client cannot see internal note
Manager generates weekly report
```

## Debugging Notes

Create:

```txt
docs/debugging-notes.md
```

Include at least 3 debugging stories:

```txt
Permission isolation bug
Invalid status transition bug
Weekly report internal-note leak bug
```

## Vertical Slice

```txt
Fresh clone
↓
Run local setup
↓
Run tests
↓
Open app
↓
Use demo accounts
↓
Complete full client ticket workflow
↓
Generate weekly report
```

## Done When

- CI passes.
- Docker Compose works.
- Tests cover core business rules.
- README is clear and professional.
- Screenshots are included.
- Debugging notes are included.
- Demo accounts are included.
- Project can be explained in resume bullets.

## Build-and-Revise Checkpoint

Ask:

```txt
Is the project polished enough to show to a recruiter?
Can I explain the business problem in one sentence?
Can I demo the project in 3 minutes?
Are there unfinished features that should be removed from the README?
```

## Possible Revisions

Acceptable revisions:

- Skip live deployment if local Docker + deployment guide is strong.
- Remove half-finished advanced features.
- Replace complex charts with stable tables.
- Use screenshots instead of a demo video if needed.

Do not revise away:

- CI
- Core tests
- README
- Demo accounts
- Debugging notes

---

# Solo Developer Workflow

If you are working alone, still distribute tasks into issues.

Recommended weekly flow:

```txt
Monday: choose capstone tasks
Tuesday-Wednesday: build vertical slice
Thursday: test and fix bugs
Friday: update docs, screenshots, and revision notes
Weekend: review scope and plan next capstone
```

Do not open too many tasks at once.

Recommended limit:

```txt
Active tasks at one time: 3 to 5
Active capstones at one time: 1
```

---

# Team / Capstone Group Workflow

If this becomes a team/capstone project, distribute by ownership but keep everyone aligned to the same capstone.

| Role | Responsibility |
|---|---|
| Backend Owner | APIs, database, auth, business logic, tests |
| Frontend Owner | UI pages, forms, dashboards, API integration |
| Testing/DevOps Owner | Docker, CI, integration tests, deployment |
| Product/Docs Owner | README, screenshots, user stories, demo script, issue tracking |

Example for Ticket Workflow capstone:

| Owner | Tasks |
|---|---|
| Backend Owner | Ticket API, state machine, database migration |
| Frontend Owner | Ticket list, create form, ticket detail page |
| Testing/DevOps Owner | API tests, Docker check, CI update |
| Product/Docs Owner | Ticket lifecycle diagram, README update, screenshot |

Important rule:

> Everyone should contribute to the same vertical workflow, not separate unrelated features.

---

# Change Management Rules

Create a file:

```txt
CHANGELOG.md
```

Use it to record plan changes.

## Change Log Template

```md
## Plan Change — Email Notifications

Date: YYYY-MM-DD

Original Plan:
Send real email notifications through an external provider.

Revised Plan:
Use Mailpit for local email simulation and store notification jobs in PostgreSQL.

Reason:
This proves async notification design without requiring paid email setup or production secrets.

Impact:
- Keeps project easier to run locally
- Still supports future real email provider integration
- Reduces deployment complexity
```

## When to Revise the Plan

Revise the plan when:

- A feature is too large for the current timeline.
- A simpler solution proves the same engineering skill.
- A bug reveals a better architecture.
- A job description needs a different emphasis.
- A feature does not improve the resume or demo.
- The project is becoming too hard to finish.

## When Not to Revise the Plan

Do not revise the plan just because:

- A feature is boring.
- You want to start a newer technology.
- You want to add AI before the core workflow works.
- You want to redesign the UI instead of finishing backend logic.
- You are avoiding tests.

---

# Scope Control Rules

## Must Finish Before Adding Advanced Features

Finish these first:

```txt
Auth
Roles
Ticket workflow
Internal notes/client comments
SLA tracking
Dashboard
Weekly report generator
Tests
README
Docker Compose
CI
```

Only after these are stable, consider:

```txt
AI ticket summary
AI weekly report draft
Slack/Discord integration
Real email provider
S3 file storage
Billing module
React Native app
Advanced analytics
```

## Red Flag Features

Delay these if the core app is not finished:

- AI chat assistant
- Mobile app
- Payment system
- Multi-language support
- Complex real-time collaboration
- Advanced charting
- Full production cloud architecture

These are useful later, but they can distract from finishing the main project.

---

# Definition of Done

A capstone is not finished when the code “mostly works.”

A capstone is finished only when:

```txt
Feature works from UI to database
Backend validates input
Permission rules are enforced
Error states are handled
At least one meaningful test is added
README/docs are updated
Revision notes are written if plan changed
Docker/local setup still works
```

---

# Final Project Acceptance Checklist

Use this before putting ClientFlow on your resume.

## Product

- [ ] The app solves a clear productivity problem.
- [ ] A client can submit a request.
- [ ] Staff can manage ticket work.
- [ ] Manager can view workload and SLA status.
- [ ] Weekly report generation works.

## Backend

- [ ] Spring Boot REST API is organized by domain.
- [ ] PostgreSQL persistence works.
- [ ] Flyway migrations are included.
- [ ] Auth and role checks work.
- [ ] Organization isolation is enforced.
- [ ] Business rules are tested.

## Frontend

- [ ] Login flow works.
- [ ] Role-based pages work.
- [ ] Ticket list/detail/create pages work.
- [ ] Dashboard is useful and readable.
- [ ] Loading/error/empty states exist.

## Testing

- [ ] Unit tests exist.
- [ ] Integration tests exist.
- [ ] Permission tests exist.
- [ ] At least one E2E workflow exists.
- [ ] CI runs tests.

## DevOps

- [ ] Docker Compose works.
- [ ] `.env.example` exists.
- [ ] GitHub Actions CI exists.
- [ ] Health endpoint exists.
- [ ] Deployment guide or live demo exists.

## Documentation

- [ ] README explains problem and solution.
- [ ] Setup guide is clear.
- [ ] Demo accounts are listed.
- [ ] Screenshots are included.
- [ ] Architecture diagram is included.
- [ ] Debugging notes are included.
- [ ] Resume bullets are included or drafted.

---

# Suggested Final README Feature Order

When documenting the final project, present features in this order:

```txt
1. Problem and solution
2. Demo accounts
3. Screenshots
4. Core workflows
5. Tech stack
6. Architecture
7. Database design
8. API documentation
9. Testing
10. Docker/local setup
11. CI/CD
12. Debugging notes
13. Future improvements
```

This order helps recruiters understand the value quickly before reading technical details.

---

# Resume Positioning

> **Final-state template — not current status.** The resume title, stack, and
> bullets below describe the *full* ClientFlow scope once every milestone is
> built. They are aspirational copy for the finished project, not a statement of
> what exists today. As of **Capstone 5**, the foundation, JWT authentication,
> role-based authorization, organization isolation, the ticket workflow
> (create/assign/state-machine transitions), ticket comments with
> internal-note privacy, and SLA tracking (deadline calculation, status badges,
> filter chips, dashboard overdue/due-soon cards and attention list) are
> implemented. The following are **not built yet** and must not be claimed until
> their milestones ship: weekly client reports, audit logging, full workload
> dashboard, notification job design, file attachments, and
> JUnit/Testcontainers integration tests. Use only the bullets that match
> implemented work until the project is complete.

Use this project as a production full-stack portfolio project.

Recommended resume title:

```txt
ClientFlow — Production Client Operations Portal
```

Recommended resume stack:

```txt
Java 21, Spring Boot, Spring Security, PostgreSQL, Flyway, React/TypeScript, Docker Compose, GitHub Actions, JUnit, Testcontainers
```

Recommended resume bullets:

```md
- Built a production-style client operations portal with role-based JWT authentication, organization-level access control, ticket lifecycle management, internal notes, client comments, SLA tracking, and weekly client report generation.
- Implemented Spring Boot REST APIs with PostgreSQL/Flyway persistence, state-machine validation for ticket status transitions, audit logging, dashboard summary APIs, and background notification job design.
- Added JUnit/Testcontainers integration tests to verify authentication, permission isolation, ticket workflows, SLA rules, report generation, and database-backed API behavior.
- Containerized the full stack with Docker Compose and added GitHub Actions CI to run tests, build the app, and support production-style project documentation.
```

---

# Recommended Execution Order

Follow this order unless a technical blocker forces revision:

```txt
1. Project foundation
2. Auth, roles, and organization isolation
3. Ticket workflow and state machine
4. Comments and internal notes
5. SLA tracking
6. Dashboard and workload view
7. Weekly report generator
8. Notifications and attachments
9. Testing, CI, deployment, and polish
```

Final rule:

> Build vertically, test continuously, document as you go, and revise the plan only when the revision helps you finish a stronger project.
