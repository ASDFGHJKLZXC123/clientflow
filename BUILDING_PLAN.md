# ClientFlow — Production Client Operations Portal

## 1. Project Summary

**ClientFlow** is a production-style client operations platform for agencies, consultants, IT support teams, and small businesses that manage client requests.

The app turns scattered client communication into structured tickets and assigns work through a role-based ticket workflow with SLA deadline tracking. Planned future capabilities include automated triage and weekly client status report generation. Internal notes, client-visible comments, and SLA tracking are already built (Capstone 5).

This project is designed to prove more than basic CRUD. It should show:

- Full-stack production app structure
- Role-based authentication and authorization
- PostgreSQL-backed business workflows
- Spring Boot REST API design
- React/TypeScript or Next.js frontend dashboard
- Docker Compose local development
- CI/CD with GitHub Actions
- Unit, integration, API, and E2E testing
- Client-facing documentation and handoff readiness

---

## 2. Why This Project Is Worth Building

A normal ticket app is too simple. ClientFlow is stronger because it solves a real productivity problem.

Many teams manage client work across email, spreadsheets, Slack/Discord, shared documents, and manual follow-ups. This creates common problems:

- Client requests are easy to lose.
- Teams do not know who owns each request.
- Managers cannot see overdue work quickly.
- Clients keep asking for status updates.
- Internal notes may accidentally be shared with clients.
- Weekly reporting takes too much manual effort.

ClientFlow addresses this by centralizing requests into structured tickets with role-based workflow. Current built behavior includes structured tickets, role-based workflow (Manager/Staff/Client), internal and client-facing comments, and SLA deadline tracking with status badges, filters, and an overdue/due-soon dashboard attention view. Roadmap targets include automated triage, notifications, customizable SLA rules, scheduled SLA recalculation, and weekly report generation.

**Portfolio positioning (target — describes full planned scope, not current status):**

> Building a production-style workflow platform that improves client/team productivity by turning scattered client requests into structured tickets with team assignment, lifecycle state machines, and SLA deadline tracking; planned additions include automated triage, notifications, customizable SLA rules, and weekly report generation.

---

## 3. Project Strategy

ClientFlow is being built **from scratch** as a true production-style project, delivered in capstones rather than upgraded from a pre-existing codebase. Capstone 1 stood up the foundation skeleton; later capstones add the application capabilities.

### Current foundation (Capstone 1 — built and verified)

What actually exists in the repo today:

- Java 21 / Spring Boot backend skeleton with a `GET /api/health` endpoint, security/error-handling wiring, OpenAPI/Swagger docs (springdoc — public locally, locked down in prod), and passing tests
- Flyway migration creating the `organizations`, `users`, and `tickets` tables (schema scaffolding only, with same-org composite foreign keys)
- React + TypeScript + Vite + Material UI frontend shell with `/` and `/status` routes and an API client
- Docker Compose (`postgres`, `backend`, `frontend`), backend/frontend Dockerfiles, and GitHub Actions CI
- PostgreSQL, env example files, and local setup documentation

See `docs/capstone-logs/capstone-1-foundation.md` for the implementation and verification record.

### Current application slice (Capstone 2 — built and verified)

Added on top of the foundation and now in the repo:

- JWT authentication (`POST /api/auth/login`, `GET /api/auth/me`) with a stateless security filter chain and bcrypt password verification
- Role-based authorization across four roles (`PLATFORM_ADMIN`, `COMPANY_MANAGER`, `STAFF`, `CLIENT_USER`)
- Organization isolation on the role-scoped roster endpoint `GET /api/organizations/{organizationId}/users`
- Seeded demo accounts via Flyway migration `V2__seed_demo_accounts.sql`
- Frontend auth provider, `/login` page, and protected `/dashboard` and `/organization/users` routes with role gating
- Foundation and auth documentation (`README.md`, `docs/api.md`, `docs/architecture.md`, `docs/local-setup.md`)

See `docs/capstone-logs/capstone-2-auth-roles-org-isolation.md` for the implementation and verification record.

### Current application slice (Capstone 3 — built and verified)

Added on top of the Capstone 2 auth layer and now in the repo:

- Ticket domain: `Ticket` entity, `TicketStatus`/`TicketPriority`/`TicketCategory` enums, `TicketRepository`, `TicketStateMachine`, `TicketService`, `TicketController`, and DTOs
- Endpoints: `GET /api/tickets`, `POST /api/tickets`, `GET /api/tickets/{id}`, `POST /api/tickets/{id}/assign`, `POST /api/tickets/{id}/status`
- State machine enforcing valid transitions; invalid moves return `400`; `ASSIGNED` is only reachable via the assign endpoint
- Permission model per role and org (platform admin can assign cross-org but assignee must still be same-org; `PLATFORM_ADMIN` forbidden from ticket creation; `CLIENT_USER` forbidden from assign/status transitions)
- Frontend ticket list (`/tickets`), create form (`/tickets/new`), and detail page (`/tickets/:id`) with role-gated nav and controls
- Updated docs: `docs/api.md`, `docs/architecture.md`, `docs/local-setup.md`, `README.md`, `incomplete.md`, and Capstone 3 log

See `docs/capstone-logs/capstone-3-ticket-workflow.md` for the implementation and verification record.

### Current application slice (Capstone 4 — built and verified)

Added on top of the Capstone 3 ticket workflow and in the repo:

- Flyway migration `V3__add_ticket_comments.sql` creating `ticket_comments` with `visibility` (`INTERNAL` | `CLIENT_VISIBLE`), body, author, ticket, org, timestamps, and same-org composite FK constraints
- `GET /api/tickets/{ticketId}/comments` — lists visible comments; `CLIENT_USER` gets only `CLIENT_VISIBLE` after ticket ownership check; staff/manager/platform admin get both visibility types for tickets they can read
- `POST /api/tickets/{ticketId}/comments` — creates comments; `COMPANY_MANAGER`/`STAFF`/`CLIENT_USER` can create; `CLIENT_USER` limited to `CLIENT_VISIBLE`; `PLATFORM_ADMIN` receives `403`
- Frontend comment thread on `TicketDetailPage`: loading/error/empty states, visibility badges, author/role/timestamp/body; visibility selector for staff/managers; client sees no internal option; platform admin sees thread but no composer
- Updated docs: `docs/api.md`, `docs/architecture.md`, `docs/local-setup.md`, `README.md`, `incomplete.md`, and Capstone 4 log

See `docs/capstone-logs/capstone-4-comments-internal-notes.md` for the implementation and verification record.

### Current application slice (Capstone 5 — built and verified)

Added on top of the Capstone 4 comments layer and in the repo:

- `TicketSlaStatus` enum: `ON_TRACK`, `DUE_SOON`, `OVERDUE`, `PAUSED_WAITING_ON_CLIENT`, `RESOLVED`
- `SlaService` with fixed priority deadline rules, first-response SLA evaluation while ticket is in `NEW`/`TRIAGED`/`ASSIGNED`, WAITING_ON_CLIENT pause, and 4-hour DUE_SOON window for any active deadline
- Flyway migration `V4__add_sla_status.sql` adding `sla_status` with default `ON_TRACK` and indexes
- `firstResponseDueAt`, `resolutionDueAt`, and `slaStatus` fields in all ticket responses
- Frontend: SLA badges and active due date on ticket list; `?sla=` filter chips; SLA status and deadlines on ticket detail; overdue/due-soon cards and attention list on dashboard

See `docs/capstone-logs/capstone-5-sla-tracking.md` for the implementation and verification record.

### Planned future capabilities (not yet built)

These are designed in the sections below but are **not** implemented yet — they are the work of Capstone 6 and beyond:

- Public self-registration and refresh tokens
- Customizable per-organization SLA rules; scheduled SLA recalculation job
- Email notifications and a notification job worker
- File attachments and audit logs
- Weekly client status report generation
- Endpoint-level OpenAPI/API docs and examples for each new API as it is built (the OpenAPI/Swagger surface itself is already wired in Capstone 1)
- JUnit/Testcontainers integration tests
- Production secrets/configuration and deployment hardening

---

## 4. Target Users and Roles

ClientFlow should support four roles.

| Role | Description | Main Permissions |
|---|---|---|
| Platform Admin | Owns the whole platform | Manage organizations, demo data, global settings |
| Company Manager | Runs one company/workspace | Manage staff, clients, tickets, reports, SLA settings |
| Staff / Agent | Works on client requests | View assigned tickets, update status, add notes, respond to clients |
| Client User | External customer | Submit requests, view public updates, upload files, respond to comments |

This is important because role-based access makes the project look more production-ready than a simple task tracker.

---

## 5. Core Features

### 5.1 Client Request Intake

Clients can submit a structured request instead of sending messy emails.

Request form fields:

- Title
- Description
- Category
- Client priority
- Related project/account
- Preferred deadline
- Attachments
- Contact person

Categories:

```txt
BUG
FEATURE_REQUEST
BILLING
SUPPORT
ONBOARDING
GENERAL
```

Productivity value:

- Converts unstructured messages into structured tickets.
- Reduces manual clarification work.
- Gives the team a consistent request format.

---

### 5.2 Automatic Ticket Triage

When a ticket is created, the backend should suggest:

- Priority
- SLA deadline
- Category
- Suggested assignee
- Whether manager review is needed

Start with rule-based logic. AI can be added later.

Example rules:

```txt
If category = BILLING and client plan = PREMIUM
then priority = HIGH
and first response deadline = 24 hours.

If category = BUG and client priority = URGENT
then priority = URGENT
and manager review = true.

If category = ONBOARDING
then assign to onboarding staff group.
```

Productivity value:

- Saves managers time.
- Reduces manual sorting.
- Makes ticket handling consistent.

---

### 5.3 Ticket Lifecycle State Machine

Ticket status should not be updated randomly. Use a state machine to enforce valid workflow transitions.

Statuses:

```txt
NEW
TRIAGED
ASSIGNED
IN_PROGRESS
WAITING_ON_CLIENT
BLOCKED
READY_FOR_REVIEW
RESOLVED
CLOSED
```

Allowed transitions:

```txt
NEW -> TRIAGED
TRIAGED -> ASSIGNED
ASSIGNED -> IN_PROGRESS
IN_PROGRESS -> WAITING_ON_CLIENT
IN_PROGRESS -> BLOCKED
IN_PROGRESS -> READY_FOR_REVIEW
WAITING_ON_CLIENT -> IN_PROGRESS
BLOCKED -> IN_PROGRESS
READY_FOR_REVIEW -> RESOLVED
RESOLVED -> CLOSED
```

Invalid examples:

```txt
NEW -> CLOSED
TRIAGED -> RESOLVED
CLOSED -> IN_PROGRESS
```

Productivity value:

- Keeps workflow clean.
- Prevents messy ticket states.
- Shows strong backend business logic.

---

### 5.4 Internal Notes vs Client Comments

Each ticket should support two communication types.

| Type | Visible to Client? | Example |
|---|---:|---|
| Internal Note | No | “Confirm requirement before estimating.” |
| Client Comment | Yes | “We are reviewing this and will update you tomorrow.” |

Rules:

- Client users can only see client-visible comments.
- Staff and managers can see both internal notes and client comments.
- Weekly client reports must not include internal notes.

Productivity value:

- Staff can collaborate privately.
- Clients receive clean communication.
- Reduces accidental information leaks.

---

### 5.5 SLA Tracking

Each ticket should track deadlines and SLA status.

Important fields:

- Created time
- First response deadline
- Resolution deadline
- First response time
- Resolved time
- SLA status

SLA statuses:

```txt
ON_TRACK
DUE_SOON
OVERDUE
PAUSED_WAITING_ON_CLIENT
RESOLVED
```

Dashboard metrics:

- Open tickets
- Overdue tickets
- Due today
- Waiting on client
- Average first response time
- Average resolution time

Productivity value:

- Managers can see urgent work quickly.
- Staff can prioritize better.
- Clients get more predictable service.

---

### 5.6 Assignment and Workload Dashboard

Managers should see team workload.

Example dashboard table:

| Staff | Open Tickets | High Priority | Overdue | Avg Resolution Time |
|---|---:|---:|---:|---:|
| Alice | 8 | 2 | 1 | 2.3 days |
| Bob | 4 | 0 | 0 | 1.6 days |
| Chris | 12 | 4 | 3 | 4.1 days |

Productivity value:

- Managers can rebalance work.
- Reduces hidden bottlenecks.
- Makes staffing decisions easier.

---

### 5.7 Weekly Client Status Report Generator

This is one of the strongest productivity features.

A manager clicks:

```txt
Generate Weekly Report
```

The system creates a report like this:

```md
# Weekly Status Report — Acme Corp

## Resolved This Week
- Fixed login bug affecting admin users.
- Updated billing export format.

## In Progress
- Building dashboard filter feature.
- Reviewing onboarding form changes.

## Waiting on Client
- API integration is blocked until credentials are provided.

## Next Steps
- Client to send API credentials.
- Team to finish dashboard filter by Friday.
```

Version 1 can use normal backend logic. Version 2 can add AI summarization.

Productivity value:

- Saves managers from writing manual reports.
- Gives clients a clear summary.
- Shows strong business/product thinking.

---

### 5.8 Email Notification Queue

Events that should create notification jobs:

- New ticket submitted
- Ticket assigned
- Client comment added
- Internal status changed
- Ticket due soon
- Ticket overdue
- Ticket resolved
- Weekly report generated

Do not send emails directly inside the API request. Use a notification job table and a background worker.

Flow:

```txt
API request -> create notification job -> worker sends email -> update job status
```

Productivity value:

- Users stay updated automatically.
- The API remains fast.
- Failed notifications can be retried.

---

### 5.9 File Attachments

Support file metadata first.

Attachment fields:

- File name
- File type
- File size
- Uploaded by
- Ticket ID
- Storage path / storage URL
- Created time

Development version:

```txt
Store files in local /uploads folder.
```

Production-style design:

```txt
Replace local storage with AWS S3, Azure Blob Storage, or GCP Cloud Storage.
```

Productivity value:

- Clients can upload screenshots, logs, forms, and documents.
- Staff can keep all request context inside one ticket.

---

### 5.10 Audit Log

Every important action should be recorded.

Examples:

```txt
Alice changed ticket status from TRIAGED to ASSIGNED.
Bob added an internal note.
Client David uploaded screenshot.png.
System marked ticket as OVERDUE.
```

Audit log fields:

- Actor user ID
- Action type
- Entity type
- Entity ID
- Old value JSON
- New value JSON
- Timestamp
- Request ID

Productivity value:

- Teams can understand what happened without asking everyone.
- Helps debugging and accountability.
- Makes the app feel closer to enterprise software.

---

## 6. Recommended Tech Stack

### Backend

Continue the from-scratch Spring Boot backend whose foundation was built in Capstone 1. The list below is the target backend stack for the full project. JWT authentication is implemented in Capstone 2 (on top of the Capstone 1 Spring Security wiring); Testcontainers and the later advanced capabilities are not built yet and remain future work. Swagger/OpenAPI is already wired in the foundation; later capstones add endpoint docs/examples as new APIs are built.

- Java 21
- Spring Boot 3.x
- Spring Security
- JWT authentication
- Spring Data JPA
- PostgreSQL
- Flyway migrations
- Swagger/OpenAPI
- JUnit 5
- Mockito
- Testcontainers
- Spring Boot Actuator

### Frontend

You have two realistic choices.

#### Option A — Faster path

Keep the current frontend:

- React
- TypeScript
- Vite
- Material UI

Use this if the goal is to finish quickly.

#### Option B — Stronger portfolio path

Rebuild or upgrade the frontend with:

- Next.js App Router
- TypeScript
- Tailwind CSS
- TanStack Query
- React Hook Form
- Zod
- Playwright

Use this if you want stronger frontend/CMS/e-commerce style proof later.

**Recommendation:** Keep the Spring Boot backend. Upgrade the frontend only if the core production features are already complete.

### DevOps

- Docker Compose
- GitHub Actions
- `.env.example`
- Separate dev/prod config
- Health checks
- Structured logs
- Deployment README

---

## 7. System Architecture

```mermaid
flowchart TD
    A[Client Browser] --> B[Frontend App]
    B --> C[Spring Boot REST API]
    C --> D[(PostgreSQL)]
    C --> E[(Redis or Scheduled Worker)]
    C --> F[File Storage]
    E --> G[Email Provider or Mailpit]
    C --> H[Swagger/OpenAPI Docs]
```

The diagram above is the **target** full architecture. Redis (or a scheduled
worker), file storage, and an email provider/Mailpit are **future optional**
components and are not wired up yet.

Current local development services (the Docker Compose stack today):

```txt
frontend
backend
postgres
```

Future optional services (not in the current Compose stack):

```txt
redis    # notification queue / scheduled worker (future)
mailpit  # local email capture for notifications (future)
```

---

## 8. Database Design

Use PostgreSQL with Flyway migrations.

### 8.1 organizations

```sql
id UUID PRIMARY KEY
name VARCHAR(255) NOT NULL
plan_type VARCHAR(50) NOT NULL
created_at TIMESTAMP NOT NULL
updated_at TIMESTAMP NOT NULL
```

### 8.2 users

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
email VARCHAR(255) UNIQUE NOT NULL
password_hash VARCHAR(255) NOT NULL
full_name VARCHAR(255) NOT NULL
role VARCHAR(50) NOT NULL
status VARCHAR(50) NOT NULL
created_at TIMESTAMP NOT NULL
updated_at TIMESTAMP NOT NULL
```

Roles:

```txt
PLATFORM_ADMIN
COMPANY_MANAGER
STAFF
CLIENT_USER
```

### 8.3 tickets

> **Note:** `sla_status` was added by `V4__add_sla_status.sql` (Capstone 5).
> `resolved_at` and `closed_at` are future additions (not yet in the schema).
> The V1 actual column name is `assignee_id`; `description` is nullable in V1.

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
client_id UUID REFERENCES users(id)
assignee_id UUID REFERENCES users(id)          -- V1 actual column name
title VARCHAR(255) NOT NULL
description TEXT                               -- nullable in V1
category VARCHAR(50) NOT NULL
priority VARCHAR(50) NOT NULL
status VARCHAR(50) NOT NULL
sla_status VARCHAR(50) NOT NULL DEFAULT 'ON_TRACK'  -- added V4 (Capstone 5)
first_response_due_at TIMESTAMP
resolution_due_at TIMESTAMP
-- resolved_at TIMESTAMP                      -- future
-- closed_at TIMESTAMP                        -- future
created_at TIMESTAMP NOT NULL
updated_at TIMESTAMP NOT NULL
```

### 8.4 ticket_comments

> **Note:** This reflects the actual V3 schema created by `V3__add_ticket_comments.sql` (Capstone 4).

```sql
id UUID PRIMARY KEY DEFAULT gen_random_uuid()
ticket_id UUID NOT NULL
author_id UUID NOT NULL
organization_id UUID NOT NULL
body TEXT NOT NULL
visibility TEXT NOT NULL CHECK (visibility IN ('INTERNAL', 'CLIENT_VISIBLE'))
created_at TIMESTAMP NOT NULL DEFAULT now()
updated_at TIMESTAMP NOT NULL DEFAULT now()
FOREIGN KEY (ticket_id, organization_id) REFERENCES tickets(id, organization_id)
FOREIGN KEY (author_id, organization_id) REFERENCES users(id, organization_id)
```

Visibility values:

```txt
INTERNAL
CLIENT_VISIBLE
```

### 8.5 attachments

```sql
id UUID PRIMARY KEY
ticket_id UUID REFERENCES tickets(id)
uploaded_by_id UUID REFERENCES users(id)
file_name VARCHAR(255) NOT NULL
content_type VARCHAR(100) NOT NULL
size_bytes BIGINT NOT NULL
storage_path TEXT NOT NULL
created_at TIMESTAMP NOT NULL
```

### 8.6 audit_logs

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
actor_id UUID REFERENCES users(id)
action_type VARCHAR(100) NOT NULL
entity_type VARCHAR(100) NOT NULL
entity_id UUID NOT NULL
old_value_json JSONB
new_value_json JSONB
request_id VARCHAR(100)
created_at TIMESTAMP NOT NULL
```

### 8.7 notification_jobs

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
recipient_email VARCHAR(255) NOT NULL
template_name VARCHAR(100) NOT NULL
payload_json JSONB NOT NULL
status VARCHAR(50) NOT NULL
attempt_count INT NOT NULL DEFAULT 0
last_error TEXT
scheduled_at TIMESTAMP NOT NULL
sent_at TIMESTAMP
created_at TIMESTAMP NOT NULL
```

Notification job statuses:

```txt
PENDING
PROCESSING
SENT
FAILED
CANCELLED
```

### 8.8 weekly_reports

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
client_id UUID REFERENCES users(id)
report_start_date DATE NOT NULL
report_end_date DATE NOT NULL
content_markdown TEXT NOT NULL
generated_by_id UUID REFERENCES users(id)
created_at TIMESTAMP NOT NULL
```

---

## 9. Backend Package Structure

```txt
backend/
  src/main/java/com/clientflow/
    ClientFlowApplication.java

    auth/
      AuthController.java
      AuthService.java
      JwtService.java
      SecurityConfig.java
      CurrentUser.java

    users/
      User.java
      UserRepository.java
      UserService.java
      UserController.java
      dto/

    organizations/
      Organization.java
      OrganizationRepository.java
      OrganizationService.java
      OrganizationController.java
      dto/

    tickets/
      Ticket.java
      TicketRepository.java
      TicketService.java
      TicketController.java
      TicketStatus.java
      TicketPriority.java
      TicketCategory.java
      TicketStateMachine.java
      TicketComment.java
      TicketCommentRepository.java
      CommentService.java
      CommentVisibility.java
      dto/

    attachments/
      Attachment.java
      AttachmentRepository.java
      AttachmentService.java
      AttachmentController.java

    reports/
      WeeklyReport.java
      WeeklyReportRepository.java
      WeeklyReportService.java
      WeeklyReportController.java

    notifications/
      NotificationJob.java
      NotificationJobRepository.java
      NotificationService.java
      NotificationWorker.java

    audit/
      AuditLog.java
      AuditLogRepository.java
      AuditService.java

    dashboard/
      DashboardController.java
      DashboardService.java
      dto/

    common/
      ApiError.java
      GlobalExceptionHandler.java
      PageResponse.java
      RequestContext.java
```

---

## 10. API Design

### 10.1 Auth APIs

```http
POST /api/auth/register
POST /api/auth/login
POST /api/auth/refresh
GET  /api/auth/me
```

### 10.2 Organization APIs

```http
GET    /api/organizations
POST   /api/organizations
GET    /api/organizations/{id}
PATCH  /api/organizations/{id}
```

### 10.3 User APIs

```http
GET    /api/users
POST   /api/users/invite
GET    /api/users/{id}
PATCH  /api/users/{id}
PATCH  /api/users/{id}/role
PATCH  /api/users/{id}/status
```

### 10.4 Ticket APIs

```http
GET    /api/tickets
POST   /api/tickets
GET    /api/tickets/{id}
PATCH  /api/tickets/{id}
POST   /api/tickets/{id}/assign
POST   /api/tickets/{id}/transition
POST   /api/tickets/{id}/comments
GET    /api/tickets/{id}/comments
POST   /api/tickets/{id}/attachments
GET    /api/tickets/{id}/audit
```

Example transition request:

```json
{
  "nextStatus": "IN_PROGRESS",
  "reason": "Engineer started investigating the bug"
}
```

### 10.5 Dashboard APIs

```http
GET /api/dashboard/summary
GET /api/dashboard/sla
GET /api/dashboard/workload
GET /api/dashboard/activity
```

### 10.6 Report APIs

```http
POST /api/reports/weekly/generate
GET  /api/reports/weekly
GET  /api/reports/weekly/{id}
```

---

## 11. Frontend Pages

### Public Pages

```txt
/login
/register
```

### Client Pages

```txt
/client/dashboard
/client/tickets
/client/tickets/new
/client/tickets/[id]
/client/reports
/client/settings
```

### Staff Pages

```txt
/app/dashboard
/app/tickets
/app/tickets/[id]
/app/my-work
/app/reports
/app/clients
/app/settings
```

### Manager/Admin Pages

```txt
/admin/dashboard
/admin/users
/admin/organizations
/admin/sla-rules
/admin/audit-logs
/admin/reports
```

---

## 12. Frontend Component Plan

```txt
components/
  layout/
    AppShell.tsx
    Sidebar.tsx
    TopNav.tsx

  auth/
    LoginForm.tsx
    ProtectedRoute.tsx

  tickets/
    TicketTable.tsx
    TicketCard.tsx
    TicketStatusBadge.tsx
    TicketPriorityBadge.tsx
    TicketForm.tsx
    TicketCommentThread.tsx
    TicketTimeline.tsx
    TicketAttachmentList.tsx

  dashboard/
    MetricCard.tsx
    SLAStatusChart.tsx
    WorkloadTable.tsx
    RecentActivityFeed.tsx

  reports/
    WeeklyReportPreview.tsx
    ReportGenerateButton.tsx

  shared/
    EmptyState.tsx
    LoadingState.tsx
    ErrorMessage.tsx
    ConfirmDialog.tsx
```

---

## 13. MVP Levels

These levels are target completeness tiers for the full project, not capstone boundaries. The checkboxes reflect current build status: completed Capstone 1/2/3/4/5 items (foundation, JWT auth, roles, organization isolation, seed accounts, CI, tests, ticket CRUD, ticket status lifecycle, client-visible comments, internal notes, SLA deadlines, SLA filters, and overdue/due-soon dashboard attention view) are checked; not-yet-built capabilities (full dashboards, reports, audit logs, notifications, attachments, Testcontainers, deployment) remain unchecked.

### Level 1 — Basic Production MVP

Minimum resume-ready version:

- [x] JWT auth
- [x] Role-based access
- [x] Organizations/clients
- [x] Ticket CRUD
- [x] Ticket status lifecycle
- [x] Client-visible comments
- [x] Internal notes
- [x] PostgreSQL
- [x] Flyway migrations
- [x] Swagger/OpenAPI
- [x] Docker Compose
- [x] JUnit tests
- [x] README

Deliverable:

```txt
Reviewer can run the app locally and log in with demo accounts.
```

---

### Level 2 — Strong Portfolio Version

Recommended target level:

- [x] SLA deadlines
- [x] SLA dashboard (overdue/due-soon cards and attention list; full workload/assignment dashboard is future)
- [ ] Audit logs
- [ ] File attachment metadata
- [ ] Email notification jobs
- [ ] Weekly report generator
- [x] Frontend tests
- [ ] Integration tests with Testcontainers
- [x] GitHub Actions CI

Deliverable:

```txt
The app looks like a real client operations platform, not a CRUD demo.
```

---

### Level 3 — Production-Style Version

- [ ] Redis queue or scheduled notification worker
- [x] Health endpoint
- [ ] Structured logs
- [ ] Request ID tracing
- [ ] Error monitoring page or logs dashboard
- [ ] Deployment guide
- [ ] Cloud deployment
- [x] Seed demo accounts
- [ ] API collection with Postman or Bruno

Deliverable:

```txt
The project can be presented as production-style engineering work.
```

---

### Level 4 — Advanced Version

Only add these after the core project is already strong:

- [ ] AI ticket summary
- [ ] AI weekly report draft
- [ ] Slack/Discord webhook notifications
- [ ] S3-compatible file storage
- [ ] Billing module
- [ ] React Native client app
- [ ] Public client portal link

---

## 14. Business Rules

### Rule 1 — Client users cannot see internal notes

```txt
If comment.visibility = INTERNAL
and currentUser.role = CLIENT_USER
then hide the comment.
```

### Rule 2 — Users cannot access another organization’s tickets

```txt
If ticket.organization_id != currentUser.organization_id
then return 403 Forbidden.
```

### Rule 3 — Ticket status transitions must be valid

```txt
NEW can go to TRIAGED.
TRIAGED can go to ASSIGNED.
ASSIGNED can go to IN_PROGRESS.
IN_PROGRESS can go to BLOCKED, WAITING_ON_CLIENT, or READY_FOR_REVIEW.
READY_FOR_REVIEW can go to RESOLVED.
RESOLVED can go to CLOSED.
```

### Rule 4 — SLA pauses when waiting on client

```txt
If status = WAITING_ON_CLIENT
then SLA status = PAUSED_WAITING_ON_CLIENT.
```

### Rule 5 — Weekly reports only include client-visible updates

```txt
Internal notes must never appear in generated client reports.
```

---

## 15. Testing Plan

### 15.1 Backend Unit Tests

Test these service-level rules:

- Ticket state machine
- SLA calculation
- Priority calculation
- Weekly report generation
- Permission checks
- Notification job creation

Example test names:

```txt
shouldRejectInvalidTicketTransition()
shouldHideInternalCommentsFromClientUser()
shouldMarkTicketAsOverdueWhenResolutionDeadlinePassed()
shouldGenerateWeeklyReportWithOnlyClientVisibleUpdates()
shouldCreateNotificationJobWhenTicketAssigned()
```

### 15.2 Backend Integration Tests

Use Testcontainers with PostgreSQL.

Test full flows:

- Login flow
- Create ticket
- Assign ticket
- Add comment
- Check organization isolation
- Generate weekly report
- Verify Flyway migrations

### 15.3 API Tests

Create a Postman or Bruno collection for:

```txt
Login as manager
Create client user
Create ticket
Assign ticket
Add internal note
Add client comment
Transition ticket
Generate report
```

### 15.4 Frontend Component Tests

Use Vitest and React Testing Library.

Test:

```txt
TicketStatusBadge renders correct label
TicketForm validates required fields
Internal notes are hidden from client view
Dashboard shows overdue ticket count
```

### 15.5 E2E Tests

Use Playwright.

Important flows:

```txt
Client logs in -> creates ticket -> staff sees ticket -> staff responds -> client sees update
Manager logs in -> assigns ticket -> generates weekly report
Client user cannot access admin page
Client user cannot view internal notes
```

---

## 16. Debugging Writeups

Create this file:

```txt
docs/debugging-notes.md
```

Include three short debugging stories.

### Example 1 — Role Permission Bug

```md
## Role Permission Bug

Problem:
Client users could access tickets from another organization by changing the ticket ID in the URL.

Cause:
The backend checked whether the user was authenticated, but did not verify organization ownership.

Fix:
Added organization_id check in TicketService and integration tests for cross-organization access.

Result:
Unauthorized access now returns 403 Forbidden.
```

### Example 2 — Invalid Status Transition Bug

```md
## Invalid Status Transition Bug

Problem:
A ticket could move directly from NEW to CLOSED.

Cause:
The API updated the status field directly without using the TicketStateMachine.

Fix:
Moved all status updates through TicketStateMachine.validateTransition().

Result:
Invalid transitions return 400 Bad Request with a clear error message.
```

### Example 3 — Weekly Report Internal Note Risk (future scenario)

```md
## Weekly Report Internal Note Risk

Scenario (future — reports not yet built):
When the weekly report generator is implemented, a naive implementation could
include both CLIENT_VISIBLE comments and INTERNAL staff notes in the generated
report.

Risk:
The report query must filter by visibility = CLIENT_VISIBLE. Forgetting this
would expose internal staff discussion to clients.

Planned mitigation:
ReportService must filter comments by visibility before including them. A
regression test should verify that INTERNAL comments are absent from generated
reports.

Note:
The visibility filtering rule is already enforced in the comment read path
(GET /api/tickets/{id}/comments). The same logic must be applied to report
generation when that feature is built.
```

---

## 17. Docker Compose Plan

Example `compose.yaml`:

```yaml
services:
  frontend:
    build: ./frontend
    ports:
      - "3000:3000"
    environment:
      - NEXT_PUBLIC_API_URL=http://localhost:8080

  backend:
    build: ./backend
    ports:
      - "8080:8080"
    environment:
      - SPRING_PROFILES_ACTIVE=dev
      - DATABASE_URL=jdbc:postgresql://postgres:5432/clientflow
      - DATABASE_USERNAME=clientflow
      - DATABASE_PASSWORD=clientflow
      - JWT_SECRET=dev-secret-change-me
      - REDIS_URL=redis://redis:6379
    depends_on:
      - postgres
      - redis

  postgres:
    image: postgres:16
    environment:
      - POSTGRES_DB=clientflow
      - POSTGRES_USER=clientflow
      - POSTGRES_PASSWORD=clientflow
    ports:
      - "5432:5432"
    volumes:
      - postgres_data:/var/lib/postgresql/data

  redis:
    image: redis:7
    ports:
      - "6379:6379"

  mailpit:
    image: axllent/mailpit
    ports:
      - "8025:8025"
      - "1025:1025"

volumes:
  postgres_data:
```

---

## 18. GitHub Actions CI Plan

Create:

```txt
.github/workflows/ci.yml
```

The workflow should run:

```txt
Backend:
- setup Java
- run backend tests
- build backend

Frontend:
- setup Node
- install dependencies
- run lint
- run tests
- build frontend

Docker:
- build backend image
- build frontend image
```

Example workflow:

```yaml
name: CI

on:
  push:
    branches: [main]
  pull_request:

jobs:
  backend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 21
      - name: Run backend tests
        working-directory: backend
        run: ./mvnw test

  frontend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: 22
      - name: Install dependencies
        working-directory: frontend
        run: npm ci
      - name: Run frontend tests
        working-directory: frontend
        run: npm test
      - name: Build frontend
        working-directory: frontend
        run: npm run build
```

---

## 19. Deployment Plan

### Simple Portfolio Deployment

Use this if you want the fastest live demo:

- Frontend: Vercel
- Backend: Render, Railway, or Fly.io
- Database: Supabase, Neon, Railway PostgreSQL, or Render PostgreSQL

### Stronger Cloud Deployment

Use this if you want stronger cloud/devops proof:

- Backend: AWS Elastic Beanstalk or ECS
- Database: AWS RDS PostgreSQL
- Attachments: AWS S3
- Frontend: Vercel or AWS Amplify

### Minimum Deployment Proof

Your README should include:

```txt
Live frontend URL:
Backend API URL:
Swagger URL:
Demo manager account:
Demo staff account:
Demo client account:
```

Do not expose real secrets.

---

## 20. README Structure

Use this README format. **This is a final-state template** — populate the Features section to reflect only what is actually built at the time of writing. Do not carry forward unbuilt capabilities (reports, notifications, audit logs, Testcontainers) as if they exist. Internal notes, client-visible comments, and SLA tracking are built and should appear in the current features list.

```md
# ClientFlow — Production Client Operations Portal

## Overview
ClientFlow is a production-style client operations platform for managing client requests with structured ticket workflows, role-based access, and organization isolation.

## Problem
Small teams often manage client requests across email, spreadsheets, and chat. This creates lost requests, unclear ownership, manual reporting, and weak visibility.

## Solution
ClientFlow centralizes client requests into structured tickets with role-based assignment, a lifecycle state machine, and SLA deadline tracking. (Planned additions: automated triage, role-based dashboards, and weekly client report generation.)

## Demo Accounts
Manager:
Staff:
Client:

## Features (current — update this list to match what is built at README-writing time)
- Role-based authentication (Manager / Staff / Client)
- Organization isolation
- Ticket CRUD and status lifecycle
- Internal notes and client-facing comments
- SLA deadline tracking with status badges, filters, and dashboard attention view
- PostgreSQL + Flyway migrations
- Swagger/OpenAPI docs
- Docker Compose local development
- JUnit / integration tests

## Planned Features (not yet built)
- File attachments
- Audit logs
- Email notification jobs
- Weekly report generation
- Assignment dashboard

## Tech Stack
Frontend:
Backend:
Database:
Testing:
DevOps:

## Architecture
Include architecture diagram.

## Database Design
Include ERD or table summary.

## API Documentation
Swagger/OpenAPI URL.

## Running Locally
```bash
docker compose up --build
```

## Testing
Backend tests:
Frontend tests:
E2E tests:

## Debugging Notes
Link to docs/debugging-notes.md

## Deployment
Explain frontend, backend, database, and environment variables.

## Future Improvements
AI report summary, Slack integration, mobile client app, billing module.
```

---

## 21. Milestone Plan

### Milestone 1 — Project Foundation (Capstone 1, completed)

Goal: stand up the from-scratch foundation skeleton the rest of the build sits on.

Tasks:

- [x] Spring Boot backend skeleton with `GET /api/health`, security and error-handling wiring, and passing tests
- [x] Flyway migration scaffolding the `organizations`, `users`, and `tickets` tables (schema only)
- [x] React + TypeScript + Vite + Material UI frontend shell with `/` and `/status` routes and an API client
- [x] Docker Compose (`postgres`, `backend`, `frontend`), backend/frontend Dockerfiles, and GitHub Actions CI
- [x] PostgreSQL wiring, `.env.example` files, and local setup documentation

Deliverable:

```txt
Reviewer can clone the repo, run the stack with Docker Compose, and reach the health and status routes.
```

---

### Milestone 2 — Auth and Roles (Capstone 2, completed)

Goal: prove production access control.

Tasks:

- [x] JWT login
- [x] Password hashing
- [x] Role-based backend endpoints
- [x] Role-based frontend routes
- [x] Organization-level data isolation
- [x] Seed demo accounts and data
- [x] Document the new auth endpoints in the existing OpenAPI/Swagger surface and `docs/api.md`
- [x] Permission tests

Public self-registration and refresh tokens are **not** part of this milestone —
they remain future work. See
`docs/capstone-logs/capstone-2-auth-roles-org-isolation.md`.

Deliverable:

```txt
Client users cannot access staff/admin pages or another organization’s roster.
```

---

### Milestone 3 — Ticket Workflow (Capstone 3, completed)

Goal: prove backend business logic.

Tasks:

- [x] Ticket creation
- [x] Ticket assignment
- [x] Ticket transition API
- [x] Ticket state machine
- [x] Priority and category fields
- [x] Internal notes (completed in Capstone 4 / Milestone 4)
- [x] Client-visible comments (completed in Capstone 4 / Milestone 4)

Deliverable:

```txt
The app supports ticket creation, assignment, and lifecycle transitions with
role-based permission enforcement and state-machine validation.
```

See `docs/capstone-logs/capstone-3-ticket-workflow.md`.

---

### Milestone 4 — Productivity Automation

Goal: make the project more than CRUD.

Tasks:

- [x] SLA deadline calculation (Capstone 5)
- [x] Overdue detection and DUE_SOON window (Capstone 5)
- [ ] Suggested priority
- [ ] Suggested assignee
- [ ] Notification job creation
- [ ] Weekly report generation

Deliverable:

```txt
The system saves manual work by triaging, tracking, notifying, and reporting.
```

---

### Milestone 5 — Dashboard

Goal: make the project visually strong.

Tasks:

- [x] SLA overdue/due-soon metric cards and attention list (Capstone 5)
- [ ] Full manager/workload dashboard
- [ ] Staff workload table
- [ ] Recent activity feed
- [x] Ticket SLA filters (Capstone 5)
- [ ] Search
- [ ] Pagination

Deliverable:

```txt
A manager can understand team workload and urgent tickets quickly.
```

---

### Milestone 6 — Testing and Debugging Proof

Goal: make it credible for software engineering roles.

Tasks:

- [ ] Unit tests
- [ ] Integration tests
- [ ] Permission tests
- [ ] API tests
- [ ] Frontend tests
- [ ] E2E tests
- [ ] Debugging writeups

Deliverable:

```txt
README shows test commands, coverage summary, and debugging notes.
```

---

### Milestone 7 — Deployment and Polish

Goal: make it portfolio-ready.

Tasks:

- [ ] GitHub Actions CI
- [ ] Docker image build
- [ ] Production environment config
- [ ] Health endpoint
- [ ] Structured logging
- [ ] Live deployment
- [ ] Screenshots
- [ ] Demo video

Deliverable:

```txt
Public GitHub repo + live demo + professional README.
```

---

## 22. Resume Bullets

> **Template — final-state copy for the completed project.** These bullets
> describe the full ClientFlow scope once every milestone is built. They are
> **not** a claim about current status: as of Capstone 5 the foundation, JWT
> auth, role-based authorization, organization isolation, the ticket workflow
> (create/assign/status transitions with state machine), ticket comments with
> internal-note privacy, and SLA deadline tracking are implemented. Dashboards
> beyond the SLA attention view, reports, audit logs, notifications, file
> attachments, and Testcontainers tests are **not built yet**. Use these only
> once the corresponding milestones are complete.

### Strong Version

**ClientFlow — Production Client Operations Portal**  
*Java 21, Spring Boot, Spring Security, PostgreSQL, Flyway, React/TypeScript, Docker Compose, GitHub Actions, JUnit, Testcontainers*

- Built a production-style client operations portal with role-based JWT authentication, organization-level access control, ticket lifecycle management, internal notes, client comments, file attachment metadata, and audit logs.
- Implemented Spring Boot REST APIs with PostgreSQL/Flyway persistence, state-machine validation for ticket status transitions, SLA deadline tracking, workload dashboards, and weekly client report generation.
- Added backend unit and integration tests with JUnit, Mockito, and Testcontainers to verify auth, permission isolation, ticket workflows, report generation, and database-backed API behavior.
- Containerized the full stack with Docker Compose and added GitHub Actions CI to run backend/frontend tests, build artifacts, validate API behavior, and support production-style deployment documentation.

### Shorter Version

- Built a production-style client operations portal using Spring Boot, PostgreSQL, React/TypeScript, Docker Compose, and GitHub Actions, supporting JWT auth, role-based access, ticket workflows, SLA tracking, audit logs, and weekly client reports.
- Added JUnit/Testcontainers integration tests, Swagger/OpenAPI docs, structured error handling, seed demo data, and deployment-ready environment configuration.

---

## 23. GitHub Repository Description

> **Template — final-state copy for the completed project.** This describes the
> full target scope, not current status. As of Capstone 5 the repo implements the
> foundation, JWT auth, role-based authorization, organization isolation, the
> ticket workflow (create/assign/state-machine transitions), ticket comments with
> internal-note privacy, and SLA deadline tracking. Audit logs, notifications,
> reports, and Testcontainers are **not built yet**. Use this description once
> those milestones are complete.

```txt
Production-style client operations portal for managing client requests, ticket workflows, SLA deadlines, assignments, internal notes, audit logs, notifications, and weekly status reports. Built with Spring Boot, PostgreSQL, React/TypeScript, Docker Compose, GitHub Actions, JUnit, and Testcontainers.
```

---

## 24. Final Recommended Scope

For a strong junior software engineer portfolio project, finish these first:

1. Auth with four roles
2. Organization/client isolation
3. Ticket lifecycle state machine
4. SLA tracking
5. Internal notes vs client comments
6. Dashboard with workload and overdue tickets
7. Weekly report generator
8. Email notification job table
9. File attachment metadata
10. Audit logs
11. Swagger/OpenAPI
12. JUnit + Testcontainers tests
13. Docker Compose
14. GitHub Actions
15. Strong README with screenshots and debugging notes

Do not overbuild advanced AI features until the production foundation is complete.

---

## 25. Optional Future Add-ons

Add these only after the main project is polished:

| Add-on | Why It Helps |
|---|---|
| AI ticket summarization | Good for AI/productivity roles |
| AI weekly report draft | Strong productivity story |
| React Native client app | Good for mobile/frontend roles |
| Go notification worker | Good for Go/backend roles |
| Billing module | Good for fintech, insurance, mortgage, and billing roles |
| WordPress integration | Good for CMS/client web roles |
| Slack/Discord webhook | Good for workflow automation roles |
| S3 file storage | Good for cloud/devops proof |

---

## 26. Suggested Build Order

Use this order to avoid getting stuck:

1. Start from the Capstone 1 foundation skeleton and its README
2. Confirm backend, frontend, PostgreSQL, and Docker Compose run locally
3. Finish auth and role permissions
4. Build organization isolation
5. Build ticket lifecycle state machine
6. Add comments and internal notes
7. Add SLA calculation
8. Add dashboard APIs
9. Add weekly report generator
10. Add audit logs
11. Add notification job table
12. Add file attachment metadata
13. Add tests
14. Add CI
15. Add deployment docs and screenshots

---

## 27. Success Criteria

The project is resume-ready when a reviewer can:

- Clone the repo
- Run `docker compose up --build`
- Log in as manager, staff, and client
- Create a client ticket
- Assign it to staff
- Add internal and client-visible comments
- Move it through valid workflow states
- See SLA status and workload dashboard
- Generate a weekly client report
- View API docs
- Run tests successfully
- Understand the architecture from the README

