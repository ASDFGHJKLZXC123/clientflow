# ClientFlow — Production Client Operations Portal

## 1. Project Summary

**ClientFlow** is a production-style client operations platform for agencies, consultants, IT support teams, and small businesses that manage client requests.

The app turns scattered client communication into structured tickets and assigns work through a role-based ticket workflow with SLA deadline tracking. The current build is Capstone 9: auth, roles, organization isolation, ticket workflow, comments/internal notes, SLA tracking, dashboards/workload views, weekly Markdown reports, simulated notification job history, metadata-only attachment records, Testcontainers-backed migration checks, CI, deployment docs, request-id tracing, and production JWT-secret validation are implemented.

Deferred capabilities are intentionally documented as future work instead of being claimed as shipped: automatic ticket triage, audit logs, public self-registration, refresh tokens, binary attachment upload/download/storage, and real SMTP/Mailpit/email-provider delivery.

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

ClientFlow addresses this by centralizing requests into structured tickets with role-based workflow. Current built behavior includes structured tickets, role-based workflow (Manager/Staff/Client), internal and client-facing comments, SLA deadline tracking with status badges and filters, dashboard/workload APIs, weekly Markdown reports, simulated notification history, and metadata-only attachment records. Roadmap targets include automatic triage, audit logs, customizable SLA rules, public registration/refresh tokens, real email delivery, and binary file storage.

**Portfolio positioning (current build):**

> Building a production-style workflow platform that improves client/team productivity by turning scattered client requests into structured tickets with team assignment, lifecycle state machines, SLA deadline tracking, dashboards, weekly Markdown status reports, simulated notification job history, and metadata-only attachment records.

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

### Current application slice (SLA tracking — built and verified)

Added on top of the Capstone 4 comments layer and in the repo:

- `TicketSlaStatus` enum: `ON_TRACK`, `DUE_SOON`, `OVERDUE`, `PAUSED_WAITING_ON_CLIENT`, `RESOLVED`
- `SlaService` with fixed priority deadline rules, first-response SLA evaluation while ticket is in `NEW`/`TRIAGED`/`ASSIGNED`, WAITING_ON_CLIENT pause, and 4-hour DUE_SOON window for any active deadline
- Flyway migration `V4__add_sla_status.sql` adding `sla_status` with default `ON_TRACK` and indexes
- `firstResponseDueAt`, `resolutionDueAt`, and `slaStatus` fields in all ticket responses
- Frontend: SLA badges and active due date on ticket list; `?sla=` filter chips; SLA status and deadlines on ticket detail; overdue/due-soon cards and attention list on dashboard

See `docs/capstone-logs/capstone-5-sla-tracking.md` for the implementation and verification record.

### Current application slices (dashboard, reports, notifications, attachments, finish/hardening — built and verified)

Added after the SLA tracking slice and now in the repo:

- Dashboard endpoints: `GET /api/dashboard/summary`, `GET /api/dashboard/workload`, and `GET /api/dashboard/activity`, plus the React dashboard/workload UI.
- Weekly reports: `POST /api/reports/weekly`, `GET /api/reports/weekly`, and `GET /api/reports/weekly/{id}`, returning and storing Markdown generated from tickets and `CLIENT_VISIBLE` comments only.
- Notification job history: `GET /api/notifications`, automatic jobs for `NEW_TICKET_SUBMITTED`, `TICKET_ASSIGNED`, `CLIENT_COMMENT_ADDED`, `TICKET_OVERDUE`, `TICKET_RESOLVED`, and `WEEKLY_REPORT_GENERATED`, plus a scheduled worker that simulates delivery by marking `PENDING` jobs `SENT`.
- Attachment metadata: `POST /api/tickets/{id}/attachments` and `GET /api/tickets/{id}/attachments` store/list metadata fields only (`fileName`, `contentType`, `sizeBytes`, `storagePath`). No binary upload, download, or storage is implemented.
- Testing/CI/deployment polish: Maven wrapper, frontend lint, GitHub Actions backend/frontend/Docker/E2E jobs, Testcontainers-backed Postgres/Flyway checks, request-id tracing, container healthchecks, deployment docs, and production JWT-secret validation.

### Deferred capabilities

These are designed below as future work and must not be described as shipped:

- Automatic ticket triage with suggested priority/category/assignee and manager-review metadata.
- Public self-registration and refresh-token rotation.
- Customizable per-organization SLA rules and a scheduled SLA recalculation job.
- Real SMTP/Mailpit/email-provider delivery, retry/backoff delivery state, and the future notification events `TICKET_DUE_SOON` and `INTERNAL_STATUS_CHANGED`.
- Binary file upload/download/storage, whether local `/uploads` or object storage.
- Audit logs and `GET /api/tickets/{id}/audit`.
- API collection with Postman/Bruno and live cloud deployment.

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

**Current status: deferred.** The current `POST /api/tickets` implementation
uses the request-provided `category` and `priority` directly and computes SLA
deadlines from that priority. It does not persist suggested category, suggested
priority, suggested assignee, manager-review flags, or triage reasons.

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

**Current status: simulated notification job history, not real email.** The
current implementation creates notification jobs automatically for these
`NotificationEventType` values:

- `NEW_TICKET_SUBMITTED`
- `TICKET_ASSIGNED`
- `CLIENT_COMMENT_ADDED`
- `TICKET_OVERDUE`
- `TICKET_RESOLVED`
- `WEEKLY_REPORT_GENERATED`

`TICKET_DUE_SOON` and `INTERNAL_STATUS_CHANGED` are not defined events in the
current Java enum or frontend TypeScript union; they are future scope.

Do not send emails directly inside the API request. The current worker does not
call SMTP, Mailpit, or an email provider; it marks pending jobs `SENT` so the
job history proves the local workflow.

Flow:

```txt
API request -> create notification job -> worker marks simulated delivery SENT
```

Productivity value:

- Users stay updated automatically.
- The API remains fast.
- Failed notifications can be retried.

---

### 5.9 File Attachments

**Current status: metadata only.** The current app records and displays
attachment metadata. It does not accept multipart uploads, serve downloads, or
write binary files to disk/object storage.

Attachment fields:

- File name
- File type
- File size
- Uploaded by
- Ticket ID
- Storage path / storage URL
- Created time

Deferred development version:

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

**Current status: deferred.** There is no `audit_logs` table, `AuditService`, or
`GET /api/tickets/{id}/audit` endpoint in the current implementation. The
implemented `RequestIdFilter` provides the request-id source a future audit-log
implementation can reuse.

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

Continue the from-scratch Spring Boot backend whose foundation was built in Capstone 1. JWT authentication, Swagger/OpenAPI, Testcontainers-backed migration checks, Actuator health, request-id tracing, and the main ticket/report/notification/attachment metadata APIs are implemented. Automatic triage, audit logs, refresh tokens, real email delivery, and binary file storage remain future work.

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

The diagram above is the **target** full architecture. The current app has an
in-process scheduled `NotificationWorker`, but no Redis queue, no binary file
storage, and no email provider/Mailpit service. Those external components remain
future optional additions.

Current local development services (the Docker Compose stack today):

```txt
frontend
backend
postgres
```

Future optional services (not in the current Compose stack):

```txt
redis    # notification queue / retry worker (future)
mailpit  # local email capture for notifications (future)
```

---

## 8. Database Design

Use PostgreSQL with Flyway migrations.

### 8.1 organizations

```sql
id UUID PRIMARY KEY
name VARCHAR(255) NOT NULL
slug VARCHAR(255) UNIQUE NOT NULL
status VARCHAR(50) NOT NULL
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

> **Note:** `sla_status` was added by `V4__add_sla_status.sql`.
> `resolved_at` was added by `V8__add_resolved_at.sql` and is stamped when a
> ticket enters `RESOLVED`; `closed_at` remains future scope.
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
sla_status VARCHAR(50) NOT NULL DEFAULT 'ON_TRACK'  -- added V4
first_response_due_at TIMESTAMP
resolution_due_at TIMESTAMP
resolved_at TIMESTAMP                         -- added V8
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

Current scope is metadata only; `storage_path` is a logical pointer supplied by
the caller, not proof of local/object binary storage.

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
ticket_id UUID REFERENCES tickets(id)
uploaded_by_id UUID REFERENCES users(id)
file_name VARCHAR(255) NOT NULL
content_type VARCHAR(100) NOT NULL
size_bytes BIGINT NOT NULL
storage_path TEXT NOT NULL
created_at TIMESTAMP NOT NULL
```

### 8.6 audit_logs

Future/deferred. This table is not present in the current Flyway migrations.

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

Current schema from `V7__add_notifications_and_attachments.sql`:

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
event_type VARCHAR(64) NOT NULL
status VARCHAR(16) NOT NULL DEFAULT 'PENDING'
recipient_id UUID
ticket_id UUID REFERENCES tickets(id)
report_id UUID REFERENCES weekly_reports(id)
payload TEXT
created_at TIMESTAMP NOT NULL
updated_at TIMESTAMP NOT NULL
```

Current event types:

```txt
NEW_TICKET_SUBMITTED
TICKET_ASSIGNED
CLIENT_COMMENT_ADDED
TICKET_OVERDUE
TICKET_RESOLVED
WEEKLY_REPORT_GENERATED
```

Notification job statuses:

```txt
PENDING
SENT
FAILED
```

Future event/delivery scope: `TICKET_DUE_SOON`, `INTERNAL_STATUS_CHANGED`,
SMTP/Mailpit/email-provider delivery, retry attempts, last-error capture,
scheduled-at timing, and sent-at timestamps.

### 8.8 weekly_reports

Current schema from `V6__add_weekly_reports.sql`:

```sql
id UUID PRIMARY KEY
organization_id UUID REFERENCES organizations(id)
client_id UUID REFERENCES users(id)
generated_by_id UUID REFERENCES users(id)
period_start DATE NOT NULL
period_end DATE NOT NULL
title TEXT NOT NULL
content_markdown TEXT NOT NULL
created_at TIMESTAMP NOT NULL
updated_at TIMESTAMP NOT NULL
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
      AuthenticatedUser.java
      AuthUserProfile.java
      JwtAuthenticationFilter.java
      JwtProperties.java
      JwtSecretProdValidator.java
      JwtTokenService.java
      LoginRequest.java
      LoginResponse.java
      RestSecurityErrorHandler.java
      SecurityBeans.java

    users/
      UserAccount.java
      UserAccountRepository.java
      UserRole.java
      UserStatus.java

    organizations/
      Organization.java
      OrganizationRepository.java
      OrganizationStatus.java
      OrganizationUsersController.java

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
      NotificationController.java
      NotificationJob.java
      NotificationJobRepository.java
      NotificationJobResponse.java
      NotificationService.java
      NotificationEventType.java
      NotificationStatus.java
      NotificationWorker.java

    dashboard/
      DashboardController.java
      DashboardService.java
      DashboardSummaryResponse.java
      DashboardWorkloadRow.java
      DashboardActivityRow.java

    common/
      ApiError.java
      AppBeans.java
      GlobalExceptionHandler.java
      HealthController.java
      RequestIdFilter.java
      SecurityConfig.java
```

---

## 10. API Design

### 10.1 Auth APIs

Implemented:

```http
POST /api/auth/login
GET  /api/auth/me
```

Future/deferred: public self-registration (`POST /api/auth/register`) and
refresh-token rotation (`POST /api/auth/refresh`).

### 10.2 Organization APIs

Implemented:

```http
GET /api/organizations/{organizationId}/users
```

Future/deferred: broader organization CRUD.

### 10.3 User APIs

Implemented user management is limited to seeded demo accounts plus the
role-scoped organization roster above. User invitation, role changes, and status
management are future/deferred.

### 10.4 Ticket APIs

Implemented:

```http
GET    /api/tickets
POST   /api/tickets
GET    /api/tickets/{id}
POST   /api/tickets/{id}/assign
POST   /api/tickets/{id}/status
POST   /api/tickets/{id}/comments
GET    /api/tickets/{id}/comments
POST   /api/tickets/{id}/attachments
GET    /api/tickets/{id}/attachments
```

Future/deferred: general ticket patching, ticket audit history
(`GET /api/tickets/{id}/audit`), and binary attachment upload/download endpoints.

Example status request:

```json
{
  "newStatus": "IN_PROGRESS"
}
```

### 10.5 Dashboard APIs

```http
GET /api/dashboard/summary
GET /api/dashboard/workload
GET /api/dashboard/activity
```

### 10.6 Report APIs

```http
POST /api/reports/weekly
GET  /api/reports/weekly
GET  /api/reports/weekly/{id}
```

### 10.7 Notification APIs

```http
GET /api/notifications
```

---

## 11. Frontend Pages

### Public Pages

```txt
/
/status
/login
```

### Authenticated Pages

```txt
/dashboard
/organization/users
/tickets
/tickets/new
/tickets/:id
/reports/weekly
/notifications
```

Role gating:

```txt
CLIENT_USER cannot access /notifications or /reports/weekly.
PLATFORM_ADMIN cannot create tickets or comments/attachments but can view allowed records.
```

Future/deferred pages:

```txt
/register
/admin/audit-logs
binary attachment upload/download UI
automatic triage review UI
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

These levels are target completeness tiers for the full project, not capstone boundaries. The checkboxes reflect current Capstone 9 build status. Deferred capabilities such as automatic triage, audit logs, public registration/refresh tokens, real email delivery, binary file storage, API collections, and live cloud deployment remain unchecked.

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
- [x] SLA dashboard, workload table, and recent activity feed
- [ ] Audit logs
- [x] File attachment metadata
- [x] Notification job history with simulated delivery
- [x] Weekly report generator
- [x] Frontend tests
- [x] Integration tests with Testcontainers
- [x] GitHub Actions CI

Deliverable:

```txt
The app looks like a real client operations platform, not a CRUD demo.
```

---

### Level 3 — Production-Style Version

- [x] Scheduled notification worker
- [ ] Redis queue
- [x] Health endpoint
- [x] Structured logs
- [x] Request ID tracing
- [ ] Error monitoring page or logs dashboard
- [x] Deployment guide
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

### Example 3 — Weekly Report Internal Note Risk

```md
## Weekly Report Internal Note Risk

Scenario:
The weekly report generator could accidentally include both CLIENT_VISIBLE
comments and INTERNAL staff notes in the generated report.

Risk:
The report query must filter by visibility = CLIENT_VISIBLE. Forgetting this
would expose internal staff discussion to clients.

Fix:
WeeklyReportService filters comments by visibility before including them.
Regression coverage verifies that INTERNAL comments are absent from generated
reports.

Note:
The visibility filtering rule is already enforced in the comment read path
(GET /api/tickets/{id}/comments) and reused by the report generation flow.
```

---

## 17. Docker Compose Plan

Current `docker-compose.yml`:

```yaml
services:
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: ${POSTGRES_DB:-clientflow}
      POSTGRES_USER: ${POSTGRES_USER:-clientflow}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-clientflow_dev_password}
    ports:
      - "${POSTGRES_HOST_PORT:-5432}:5432"
    volumes:
      - clientflow_postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER:-clientflow} -d ${POSTGRES_DB:-clientflow}"]

  backend:
    build: ./backend
    ports:
      - "8080:8080"
    environment:
      POSTGRES_HOST: ${POSTGRES_HOST:-postgres}
      POSTGRES_PORT: 5432
      POSTGRES_DB: ${POSTGRES_DB:-clientflow}
      POSTGRES_USER: ${POSTGRES_USER:-clientflow}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-clientflow_dev_password}
    depends_on:
      postgres:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "curl -sf http://localhost:8080/api/health || exit 1"]

  frontend:
    build: ./frontend
    ports:
      - "5173:5173"
    environment:
      VITE_API_BASE_URL: ${VITE_API_BASE_URL:-}
      VITE_PROXY_API_TARGET: ${VITE_PROXY_API_TARGET:-http://backend:8080}
    depends_on:
      backend:
        condition: service_healthy

volumes:
  clientflow_postgres_data:
```

There is no current Redis, Mailpit, or upload-volume service. Those belong to
future queue/email/binary-storage work.

---

## 18. GitHub Actions CI Plan

Create:

```txt
.github/workflows/ci.yml
```

The workflow should run:

```txt
Backend:
- setup Java 21
- run backend tests with ./mvnw -B test

Frontend:
- setup Node 20.19
- install dependencies
- run lint
- run tests
- build frontend

Docker:
- build backend image
- build frontend image
- run Playwright E2E against Docker Compose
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
        run: ./mvnw -B test

  frontend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: 20.19
      - name: Install dependencies
        working-directory: frontend
        run: npm ci
      - name: Run frontend tests
        working-directory: frontend
        run: npm test -- --run

      - name: Lint
        working-directory: frontend
        run: npm run lint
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

Use this README format. Keep the Features section limited to what is actually
built. Current features include auth/roles, organization isolation, ticket
workflow, comments/internal notes, SLA tracking, dashboards/workload views,
weekly Markdown reports, simulated notification job history, attachment
metadata, Testcontainers-backed migration checks, CI, request-id tracing, and
deployment docs. Deferred capabilities such as automatic triage, audit logs,
public registration/refresh tokens, real email delivery, and binary file storage
belong under Future Work.

```md
# ClientFlow — Production Client Operations Portal

## Overview
ClientFlow is a production-style client operations platform for managing client requests with structured ticket workflows, role-based access, and organization isolation.

## Problem
Small teams often manage client requests across email, spreadsheets, and chat. This creates lost requests, unclear ownership, manual reporting, and weak visibility.

## Solution
ClientFlow centralizes client requests into structured tickets with role-based assignment, a lifecycle state machine, SLA deadline tracking, dashboards, weekly Markdown reporting, simulated notification history, and attachment metadata.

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
- Dashboard summary, workload, and recent activity views
- Weekly Markdown report generator
- Notification job history with simulated delivery
- Attachment metadata records
- PostgreSQL + Flyway migrations
- Swagger/OpenAPI docs
- Docker Compose local development
- JUnit / Testcontainers / frontend / E2E tests

## Future Work
- Automatic ticket triage
- Audit logs
- Public self-registration and refresh-token rotation
- Real SMTP/Mailpit/email-provider delivery
- Binary attachment upload/download/storage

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

- [x] SLA deadline calculation
- [x] Overdue detection and DUE_SOON window
- [ ] Suggested priority
- [ ] Suggested assignee
- [x] Notification job creation with simulated delivery
- [x] Weekly report generation

Deliverable:

```txt
The system saves manual work by triaging, tracking, notifying, and reporting.
```

---

### Milestone 5 — Dashboard

Goal: make the project visually strong.

Tasks:

- [x] SLA overdue/due-soon metric cards and attention list
- [x] Manager/workload dashboard
- [x] Staff workload table
- [x] Recent activity feed
- [x] Ticket SLA filters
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

- [x] Unit tests
- [x] Integration tests
- [x] Permission tests
- [ ] API tests
- [x] Frontend tests
- [x] E2E tests
- [x] Debugging writeups

Deliverable:

```txt
README shows test commands, coverage summary, and debugging notes.
```

---

### Milestone 7 — Deployment and Polish

Goal: make it portfolio-ready.

Tasks:

- [x] GitHub Actions CI
- [x] Docker image build
- [x] Production environment config
- [x] Health endpoint
- [x] Structured logging
- [x] Request ID tracing
- [ ] Live deployment
- [x] Screenshots
- [ ] Demo video

Deliverable:

```txt
Public GitHub repo + live demo + professional README.
```

---

## 22. Resume Bullets

These bullets describe the current Capstone 9 implementation. Do not add audit
logs, automatic triage, public registration/refresh tokens, real email delivery,
or binary file storage until those features are implemented.

### Strong Version

**ClientFlow — Production Client Operations Portal**  
*Java 21, Spring Boot, Spring Security, PostgreSQL, Flyway, React/TypeScript, Docker Compose, GitHub Actions, JUnit, Testcontainers*

- Built a production-style client operations portal with role-based JWT authentication, organization-level access control, ticket lifecycle management, internal notes, client comments, SLA tracking, weekly reports, simulated notification history, and file attachment metadata.
- Implemented Spring Boot REST APIs with PostgreSQL/Flyway persistence, state-machine validation for ticket status transitions, SLA deadline tracking, workload dashboards, weekly Markdown report generation, and metadata-only attachment records.
- Added backend unit and integration tests with JUnit, Mockito, and Testcontainers to verify auth, permission isolation, ticket workflows, report generation, and database-backed API behavior.
- Containerized the full stack with Docker Compose and added GitHub Actions CI to run backend/frontend tests, build artifacts, validate API behavior, and support production-style deployment documentation.

### Shorter Version

- Built a production-style client operations portal using Spring Boot, PostgreSQL, React/TypeScript, Docker Compose, and GitHub Actions, supporting JWT auth, role-based access, ticket workflows, SLA tracking, dashboards, notification job history, attachment metadata, and weekly client reports.
- Added JUnit/Testcontainers integration tests, Swagger/OpenAPI docs, structured error handling, seed demo data, and deployment-ready environment configuration.

---

## 23. GitHub Repository Description

This description reflects the current Capstone 9 implementation. Keep audit
logs, automatic triage, real email delivery, refresh tokens, and binary storage
out of the repository description until they ship.

```txt
Production-style client operations portal for managing client requests, ticket workflows, SLA deadlines, assignments, internal notes, simulated notification history, attachment metadata, and weekly Markdown status reports. Built with Spring Boot, PostgreSQL, React/TypeScript, Docker Compose, GitHub Actions, JUnit, and Testcontainers.
```

---

## 24. Final Recommended Scope

For the current strong junior software engineer portfolio project, these are
implemented:

1. Auth with four roles
2. Organization/client isolation
3. Ticket lifecycle state machine
4. SLA tracking
5. Internal notes vs client comments
6. Dashboard with workload and overdue tickets
7. Weekly report generator
8. Notification job table with simulated delivery
9. File attachment metadata
10. Swagger/OpenAPI
11. JUnit + Testcontainers tests
12. Docker Compose
13. GitHub Actions
14. Strong README with screenshots and debugging notes

Future expansion candidates:

1. Automatic triage
2. Audit logs
3. Public registration and refresh tokens
4. Real SMTP/Mailpit/email-provider delivery
5. Binary attachment upload/download/storage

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
10. Add notification job table
11. Add file attachment metadata
12. Add tests
13. Add CI
14. Add deployment docs and screenshots
15. Add future scope only when intentionally chosen: automatic triage, audit logs, refresh tokens, real email delivery, and binary storage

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
