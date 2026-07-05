# ClientFlow API Notes

Documents the API behavior implemented through **Capstone 9** (Testing/CI/
Deployment/Final Polish), on top of Capstone 8 Notifications and File Attachment
Metadata, Capstone 7 Weekly Client Report Generator, Capstone 6 Dashboard and
Workload View, the SLA tracking layer, ticket comments, ticket workflow,
auth/roles, and the health/docs foundation. The backend runs on port `8080`.
Endpoints not listed under "Implemented" are planned for later milestones and
are not yet available.

## Authentication model

- Authentication is **stateless JWT**. `POST /api/auth/login` returns a signed
  bearer token; clients send it on protected requests as
  `Authorization: Bearer <token>`.
- The token default lifetime is `3600` seconds (configurable via
  `CLIENTFLOW_JWT_EXPIRATION_SECONDS`). There are **no refresh tokens** and no
  public self-registration endpoint.
- Public endpoints (no token required): `POST /api/auth/login`,
  `GET /api/health`, `GET /actuator/health`, and — locally only — the
  OpenAPI/Swagger surface. Every other endpoint requires a valid token.
- Roles are `PLATFORM_ADMIN`, `COMPANY_MANAGER`, `STAFF`, `CLIENT_USER`.

### Error shape (401 / 403)

Security rejections return the same JSON `ApiError` body as the rest of the API:

```json
{
  "timestamp": "2026-06-07T12:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Authentication required",
  "path": "/api/auth/me"
}
```

- **401 Unauthorized** — no token, or a malformed/expired/bad-signature token
  (`"Invalid or expired token"`), or invalid login credentials. Login failures
  are deliberately opaque (`"Invalid email or password"`) so callers cannot
  probe which emails exist; missing, inactive, and wrong-password accounts all
  return the same 401.
- **403 Forbidden** — a valid token whose role/organization is not permitted for
  the requested resource (`"Access denied"`).

## Implemented endpoints

### POST /api/auth/login

Public. Exchanges credentials for a signed JWT and the user profile. Request
body (both fields required; email must be well-formed):

```json
{ "email": "manager@acme.test", "password": "Password123!" }
```

`200 OK` response:

```json
{
  "token": "<jwt>",
  "tokenType": "Bearer",
  "expiresInSeconds": 3600,
  "user": {
    "id": "00000000-0000-0000-0001-000000000002",
    "email": "manager@acme.test",
    "fullName": "Acme Manager",
    "role": "COMPANY_MANAGER",
    "organizationId": "00000000-0000-0000-0000-000000000002",
    "organizationName": "Acme Consulting"
  }
}
```

Bad credentials return `401` with the `ApiError` body above.

### GET /api/auth/me

Requires a valid bearer token. Re-loads the account behind the token and returns
its current profile; tokens for accounts deleted or deactivated after issuance
are rejected with `401`. `200 OK` returns the `user` object shown above (the
`AuthUserProfile`). No token (or an invalid one) returns `401`.

```bash
curl http://localhost:8080/api/auth/me \
  -H "Authorization: Bearer <token>"
```

### GET /api/organizations/{organizationId}/users

Requires a valid bearer token. Returns the organization's user roster as an
array of `AuthUserProfile` objects (ordered by full name). Access is role- and
organization-scoped:

- `PLATFORM_ADMIN` — may read **any** organization's roster.
- `COMPANY_MANAGER`, `STAFF` — may read **only their own** organization
  (`403` otherwise).
- `CLIENT_USER` — never permitted (`403`).

```bash
curl http://localhost:8080/api/organizations/00000000-0000-0000-0000-000000000002/users \
  -H "Authorization: Bearer <token>"
```

```json
[
  {
    "id": "00000000-0000-0000-0001-000000000002",
    "email": "manager@acme.test",
    "fullName": "Acme Manager",
    "role": "COMPANY_MANAGER",
    "organizationId": "00000000-0000-0000-0000-000000000002",
    "organizationName": "Acme Consulting"
  }
]
```

### GET /api/health

Application health check served by `HealthController`. Always public (no
authentication required). Returns `200 OK` with `status` and `service`:

```json
{
  "status": "UP",
  "service": "clientflow-backend"
}
```

### GET /actuator/health

Spring Boot Actuator health endpoint. Always public. The Actuator web exposure
is `health,info`; `health` is the only always-public actuator path (see
`SecurityConfig`), while `/actuator/info` requires authentication. Health details
are hidden (`management.endpoint.health.show-details: never`), so the response
reports overall status without per-component detail. Typical response:

```json
{
  "status": "UP"
}
```

## OpenAPI / Swagger docs

OpenAPI/Swagger is provided by springdoc.

- **Local (default profile):** the API docs surface is enabled and publicly
  reachable without authentication, for Capstone usability. This is gated by
  `clientflow.security.public-api-docs`, which defaults to `true`.
  - OpenAPI JSON: `GET /v3/api-docs`
  - Swagger UI: `GET /swagger-ui.html`
- **Production (`prod` profile, `application-prod.yml`):** the docs are
  disabled and not publicly reachable. `clientflow.security.public-api-docs` is
  set to `false` (so the Swagger/OpenAPI paths require authentication via
  `SecurityConfig`), and as defense in depth springdoc itself is turned off
  (`springdoc.api-docs.enabled: false` and `springdoc.swagger-ui.enabled:
  false`), so the docs are not generated or served at all.

## Ticket endpoints (Capstone 3)

All ticket endpoints require a valid bearer token. The ticket domain enforces
role- and organization-scoped access. Error responses use the same `ApiError`
JSON shape as auth errors.

### GET /api/tickets

Returns the caller's visible tickets as an array.

- `PLATFORM_ADMIN` — all tickets across all organizations.
- `COMPANY_MANAGER`, `STAFF` — all tickets in their organization.
- `CLIENT_USER` — only tickets where they are the `clientId`.

```bash
curl http://localhost:8080/api/tickets \
  -H "Authorization: Bearer <token>"
```

```json
[
  {
    "id": "00000000-0000-0000-0002-000000000001",
    "organizationId": "00000000-0000-0000-0000-000000000002",
    "organizationName": "Acme Consulting",
    "clientId": "00000000-0000-0000-0001-000000000004",
    "clientName": "Acme Client",
    "clientEmail": "client@acme.test",
    "assigneeId": null,
    "assigneeName": null,
    "assigneeEmail": null,
    "title": "Login page broken on mobile",
    "description": "The login button is not visible on small screens.",
    "category": "BUG",
    "priority": "HIGH",
    "status": "NEW",
    "slaStatus": "ON_TRACK",
    "firstResponseDueAt": "2026-06-07T14:00:00Z",
    "resolutionDueAt": "2026-06-08T10:00:00Z",
    "createdAt": "2026-06-07T10:00:00Z",
    "updatedAt": "2026-06-07T10:00:00Z"
  }
]
```

### POST /api/tickets

Creates a ticket. Requires an authenticated user. `PLATFORM_ADMIN` is not
permitted to create tickets (`403`).

Request body:

```json
{
  "title": "Login page broken on mobile",
  "description": "The login button is not visible on small screens.",
  "category": "BUG",
  "priority": "HIGH"
}
```

- `title` — required, non-blank.
- `description` — optional.
- `category` — required; one of `BUG`, `FEATURE_REQUEST`, `BILLING`,
  `SUPPORT`, `ONBOARDING`, `GENERAL`. Unknown value returns `400`.
- `priority` — required; one of `LOW`, `MEDIUM`, `HIGH`, `URGENT`. Unknown
  value returns `400`.

`201 Created` returns the new `TicketResponse`. The ticket status is set to
`NEW`, `assigneeId`/`assigneeName`/`assigneeEmail` are null, and SLA deadlines
(`firstResponseDueAt`, `resolutionDueAt`) are populated based on the ticket's
priority. `slaStatus` is initially `ON_TRACK`.

### GET /api/tickets/{id}

Returns a single ticket. The same org/role visibility rules as `GET /api/tickets`
apply. Returns `404` if the ticket does not exist. Returns `403` if the ticket
exists but is not visible to the caller (wrong org or insufficient role).

```bash
curl http://localhost:8080/api/tickets/00000000-0000-0000-0002-000000000001 \
  -H "Authorization: Bearer <token>"
```

### POST /api/tickets/{id}/assign

Assigns a ticket to a staff member and transitions the status to `ASSIGNED`.
This is the **only** path into the `ASSIGNED` status; the status endpoint does
not accept `ASSIGNED` as a target.

Permitted roles: `COMPANY_MANAGER` (own org only), `PLATFORM_ADMIN` (any org).
`STAFF` and `CLIENT_USER` receive `403`.

Request body:

```json
{ "assigneeId": "00000000-0000-0000-0001-000000000003" }
```

Validation:

- The assignee must be an active user with role `STAFF` or `COMPANY_MANAGER` in
  the **same organization as the ticket**. A wrong-org or wrong-role assignee
  returns `400`.
- The ticket must be in `NEW` or `TRIAGED` status (i.e., not already assigned or
  further along).

`200 OK` returns the updated `TicketResponse`.

### POST /api/tickets/{id}/status

Transitions the ticket to a new status via the state machine. Permitted roles:
`COMPANY_MANAGER`, `PLATFORM_ADMIN`, and the staff member currently assigned to
the ticket. `CLIENT_USER` receives `403`.

Request body:

```json
{ "status": "IN_PROGRESS" }
```

#### Status transition table

| Current status | Allowed next statuses via this endpoint |
|---|---|
| `NEW` | `TRIAGED` |
| `TRIAGED` | *(none — use assign endpoint to reach ASSIGNED)* |
| `ASSIGNED` | `IN_PROGRESS` |
| `IN_PROGRESS` | `READY_FOR_REVIEW`, `BLOCKED`, `WAITING_ON_CLIENT` |
| `BLOCKED` | `IN_PROGRESS` |
| `WAITING_ON_CLIENT` | `IN_PROGRESS` |
| `READY_FOR_REVIEW` | `RESOLVED` |
| `RESOLVED` | `CLOSED` |
| `CLOSED` | *(none — terminal)* |

An invalid transition returns `400 Bad Request` with an `ApiError` body.
An unknown status value returns `400`.

`200 OK` returns the updated `TicketResponse`.

#### Permission summary for ticket endpoints

| Endpoint | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| List / get | All orgs | Own org | Own org | Own tickets only |
| Create | `403` | Own org | Own org | Own org |
| Assign | Any org | Own org | `403` | `403` |
| Status | Yes | Yes | Assigned only | `403` |

---

## Comment endpoints (Capstone 4)

All comment endpoints require a valid bearer token. The same ticket visibility
rules as `GET /api/tickets/{id}` apply before any comment logic runs. Error
responses use the same `ApiError` JSON shape.

### GET /api/tickets/{ticketId}/comments

Returns the visible comments for a ticket as an array, ordered by `createdAt`
ascending.

**Access by role:**

| Role | Sees |
|---|---|
| `PLATFORM_ADMIN` | All visibility types for any ticket |
| `COMPANY_MANAGER`, `STAFF` | All visibility types for own-org tickets |
| `CLIENT_USER` | `CLIENT_VISIBLE` only, own tickets only |

Returns `404` if the ticket does not exist. Returns `403` if the caller cannot
read the ticket.

```bash
curl http://localhost:8080/api/tickets/00000000-0000-0000-0002-000000000001/comments \
  -H "Authorization: Bearer <token>"
```

```json
[
  {
    "id": "00000000-0000-0000-0003-000000000001",
    "ticketId": "00000000-0000-0000-0002-000000000001",
    "authorId": "00000000-0000-0000-0001-000000000003",
    "authorName": "Acme Staff",
    "authorEmail": "staff@acme.test",
    "authorRole": "STAFF",
    "body": "Looking into this now.",
    "visibility": "CLIENT_VISIBLE",
    "createdAt": "2026-06-07T11:00:00Z",
    "updatedAt": "2026-06-07T11:00:00Z"
  },
  {
    "id": "00000000-0000-0000-0003-000000000002",
    "ticketId": "00000000-0000-0000-0002-000000000001",
    "authorId": "00000000-0000-0000-0001-000000000003",
    "authorName": "Acme Staff",
    "authorEmail": "staff@acme.test",
    "authorRole": "STAFF",
    "body": "Confirmed bug; need to check the CSS breakpoint.",
    "visibility": "INTERNAL",
    "createdAt": "2026-06-07T11:05:00Z",
    "updatedAt": "2026-06-07T11:05:00Z"
  }
]
```

A `CLIENT_USER` making the same request sees only the first comment; the
`INTERNAL` comment is filtered out by the backend before the response is built.

### POST /api/tickets/{ticketId}/comments

Creates a comment on a ticket.

**Permitted roles:** `COMPANY_MANAGER`, `STAFF`, `CLIENT_USER`.
`PLATFORM_ADMIN` is **not** permitted to create comments and receives `403`.

Request body:

```json
{
  "body": "Looking into this now.",
  "visibility": "CLIENT_VISIBLE"
}
```

- `body` — required, non-blank. Blank value returns `400`.
- `visibility` — required; one of `CLIENT_VISIBLE`, `INTERNAL`. Unknown value
  returns `400`.
  - `CLIENT_USER` may only use `CLIENT_VISIBLE`. Attempting `INTERNAL` returns
    `403`.

Returns `404` if the ticket does not exist. Returns `403` if the caller cannot
read the ticket (wrong org, insufficient role) or is trying to create an
`INTERNAL` comment as a `CLIENT_USER`.

`201 Created` returns the new `CommentResponse` (same shape as the array items
above).

#### Permission summary for comment endpoints

| Endpoint | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| List comments (GET) | All tickets, all visibility | Own org, all visibility | Own org, all visibility | Own tickets, CLIENT_VISIBLE only |
| Create comment (POST) | `403` | Own org, any visibility | Own org, any visibility | Own tickets, CLIENT_VISIBLE only |

---

## SLA fields on TicketResponse (Capstone 5)

Every `TicketResponse` (from list, create, get, assign, and status endpoints)
includes three SLA fields:

| Field | Type | Description |
|---|---|---|
| `slaStatus` | string | One of `ON_TRACK`, `DUE_SOON`, `OVERDUE`, `PAUSED_WAITING_ON_CLIENT`, `RESOLVED` |
| `firstResponseDueAt` | ISO-8601 datetime or null | Deadline for the first staff response; null for tickets that predated SLA tracking |
| `resolutionDueAt` | ISO-8601 datetime or null | Deadline for full resolution; null for tickets that predated SLA tracking |

**Priority deadline rules:**

| Priority | First response | Resolution |
|---|---|---|
| `LOW` | 24 h | 5 days |
| `MEDIUM` | 8 h | 3 days |
| `HIGH` | 4 h | 24 h |
| `URGENT` | 1 h | 8 h |

**Status logic:**

- First-response SLA is evaluated (can be `DUE_SOON` or `OVERDUE`) while ticket
  status is `NEW`, `TRIAGED`, or `ASSIGNED`. Moving to `IN_PROGRESS` or later
  satisfies the first-response clock.
- `WAITING_ON_CLIENT` ticket status returns `PAUSED_WAITING_ON_CLIENT` regardless
  of deadlines.
- `RESOLVED` or `CLOSED` status returns `RESOLVED`.
- `DUE_SOON` is triggered when either active deadline falls within the next 4 hours.

---

---

## Dashboard endpoints (Capstone 6)

All dashboard endpoints require a valid bearer token. They are scoped to the
caller's organization (`PLATFORM_ADMIN` sees all organizations aggregated).
Error responses use the same `ApiError` JSON shape as other endpoints.

### GET /api/dashboard/summary

Returns aggregate ticket counts and resolution time for the caller's scope.

**Permitted roles:** All authenticated roles.

```bash
curl http://localhost:8080/api/dashboard/summary \
  -H "Authorization: Bearer <token>"
```

`200 OK` response:

```json
{
  "openTickets": 14,
  "overdueTickets": 3,
  "dueToday": 2,
  "waitingOnClient": 4,
  "resolvedThisWeek": 7,
  "averageResolutionHours": 18.5
}
```

Field notes:
- `averageResolutionHours` — average hours from creation to resolution across
  all resolved/closed tickets in the caller's scoped set; `null` if none.
- `resolvedThisWeek` — count of tickets resolved in the current calendar week.
- `dueToday` — count of active (non-RESOLVED/non-CLOSED) tickets whose active
  SLA deadline falls on today's UTC date: `firstResponseDueAt` while status is
  `NEW`/`TRIAGED`/`ASSIGNED`, otherwise `resolutionDueAt`.

### GET /api/dashboard/workload

Returns one row per staff/manager member with their current ticket load and
resolution performance.

**Permitted roles:** All authenticated roles. `CLIENT_USER` receives an empty
array (the frontend hides the workload table for `CLIENT_USER`).

```bash
curl http://localhost:8080/api/dashboard/workload \
  -H "Authorization: Bearer <token>"
```

`200 OK` response — array of workload rows:

```json
[
  {
    "userId": "00000000-0000-0000-0001-000000000003",
    "name": "Acme Staff",
    "email": "staff@acme.test",
    "role": "STAFF",
    "openTickets": 5,
    "highPriorityTickets": 2,
    "overdueTickets": 1,
    "averageResolutionHours": 12.3
  }
]
```

Field notes:
- `averageResolutionHours` — average hours from creation to resolution for all
  tickets this staff member has resolved; `null` if they have resolved none.
- `highPriorityTickets` — count of open tickets with priority `HIGH` or `URGENT`.

### GET /api/dashboard/activity

Returns a recent activity feed of tickets ordered by `updatedAt` descending.

**Permitted roles:** All authenticated roles.

```bash
curl http://localhost:8080/api/dashboard/activity \
  -H "Authorization: Bearer <token>"
```

`200 OK` response — array of activity rows:

```json
[
  {
    "id": "00000000-0000-0000-0002-000000000001",
    "title": "Login page broken on mobile",
    "status": "IN_PROGRESS",
    "priority": "HIGH",
    "slaStatus": "DUE_SOON",
    "clientName": "Acme Client",
    "assigneeName": "Acme Staff",
    "updatedAt": "2026-06-07T11:30:00Z",
    "activeDueAt": "2026-06-07T14:00:00Z"
  }
]
```

Field notes:
- `assigneeName` — `null` if the ticket has no assignee.
- `activeDueAt` — `firstResponseDueAt` while status is `NEW`/`TRIAGED`/`ASSIGNED`;
  otherwise `resolutionDueAt`. Present for any ticket status including resolved or
  waiting-on-client rows; `null` only when the ticket has no SLA deadlines.

---

## SLA filter: due_today (Capstone 6)

`/tickets?sla=due_today` — the frontend `TicketListPage` reads this URL query
param and filters the already-loaded `GET /api/tickets` result client-side. It
shows active tickets whose active SLA deadline falls on today's UTC date:
`firstResponseDueAt` while status is `NEW`/`TRIAGED`/`ASSIGNED`, otherwise
`resolutionDueAt`. `RESOLVED` and `CLOSED` tickets are excluded so the filter
reflects actionable work consistent with the dashboard "Due Today" metric. The
backend `GET /api/tickets` endpoint does not implement `?sla` query-param
filtering; all filtering is performed in the frontend after the full ticket list
is fetched.

The pre-existing `?sla=resolved` chip is also frontend-only and returns all
tickets with `RESOLVED` SLA status regardless of date.

---

---

## Weekly report endpoints (Capstone 7)

All weekly report endpoints require a valid bearer token. `CLIENT_USER` receives
`403` on all three endpoints. `COMPANY_MANAGER` and `STAFF` are scoped to their
own organization. `PLATFORM_ADMIN` may generate and retrieve reports across all
organizations. Error responses use the same `ApiError` JSON shape as other
endpoints.

Reports are stored in the `weekly_reports` table (Flyway `V6`). Each report
contains a Markdown document assembled from ticket data. Internal comments are
excluded from report generation; only `CLIENT_VISIBLE` comments feed the Next
Steps section.

### POST /api/reports/weekly

Generates and saves a weekly report for a client over a given period.

**Permitted roles:** `PLATFORM_ADMIN` (any org), `COMPANY_MANAGER` (own org),
`STAFF` (own org). `CLIENT_USER` receives `403`.

Request body:

```json
{
  "clientId": "00000000-0000-0000-0001-000000000004",
  "periodStart": "2026-06-01",
  "periodEnd": "2026-06-07"
}
```

- `clientId` — required UUID of the client user.
- `periodStart` — required ISO-8601 local date (inclusive).
- `periodEnd` — required ISO-8601 local date (inclusive).

`201 Created` response:

```json
{
  "id": "20dcffe0-71f1-49f4-b5d5-2c2410a08833",
  "organizationId": "00000000-0000-0000-0000-000000000002",
  "organizationName": "Acme Consulting",
  "clientId": "00000000-0000-0000-0001-000000000004",
  "clientName": "Acme Client",
  "generatedById": "00000000-0000-0000-0001-000000000002",
  "generatedByName": "Acme Manager",
  "periodStart": "2026-06-01",
  "periodEnd": "2026-06-07",
  "title": "Weekly Status Report — Acme Consulting",
  "contentMarkdown": "# Weekly Status Report — Acme Consulting\n...",
  "createdAt": "2026-06-07T14:23:01Z",
  "updatedAt": "2026-06-07T14:23:01Z"
}
```

The `contentMarkdown` field contains the full Markdown report with sections:
**Resolved This Week**, **In Progress**, **Blocked**, **Waiting on Client**, and
**Next Steps**. Next Steps lines are drawn from `CLIENT_VISIBLE` comments created within the
report period from the selected client's tickets; internal notes are not included.

### GET /api/reports/weekly

Lists all saved weekly reports visible to the caller.

**Permitted roles:** `PLATFORM_ADMIN` (all orgs), `COMPANY_MANAGER` (own org),
`STAFF` (own org). `CLIENT_USER` receives `403`.

```bash
curl http://localhost:8080/api/reports/weekly \
  -H "Authorization: Bearer <token>"
```

`200 OK` response — array of report objects (same shape as the `POST` response
above, including `contentMarkdown`).

### GET /api/reports/weekly/{id}

Retrieves a single saved weekly report by its UUID.

**Permitted roles:** `PLATFORM_ADMIN` (any org), `COMPANY_MANAGER` (own org),
`STAFF` (own org). `CLIENT_USER` receives `403`. Returns `404` if the report
does not exist. Returns `403` if the report exists but belongs to a different
organization and the caller is not `PLATFORM_ADMIN`.

```bash
curl http://localhost:8080/api/reports/weekly/20dcffe0-71f1-49f4-b5d5-2c2410a08833 \
  -H "Authorization: Bearer <token>"
```

`200 OK` returns the report object (same shape as the `POST` response above).

#### Permission summary for weekly report endpoints

| Endpoint | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| Generate (POST) | Any org | Own org | Own org | `403` |
| List (GET) | All orgs | Own org | Own org | `403` |
| Get by id (GET) | Any org | Own org | Own org | `403` |

---

---

## Notification endpoints (Capstone 8)

All notification endpoints require a valid bearer token. `CLIENT_USER` receives
`403` on all endpoints. `COMPANY_MANAGER` and `STAFF` see their own
organization's notification jobs. `PLATFORM_ADMIN` sees all organizations.
Error responses use the same `ApiError` JSON shape as other endpoints.

Notification jobs are created automatically by service hooks — there is no
endpoint to create them manually. **No real email provider is configured.** The
local proof of delivery is the job status advancing from `PENDING` to `SENT`
(simulated by `NotificationWorker` on a schedule). The `payload` field is a
plain string or null, not a JSON object.

### Event types

| Event type | Trigger |
|---|---|
| `NEW_TICKET_SUBMITTED` | Ticket created |
| `TICKET_ASSIGNED` | Ticket assigned to a staff member |
| `CLIENT_COMMENT_ADDED` | `CLIENT_USER` posts a `CLIENT_VISIBLE` comment; recipient is the assignee if present |
| `TICKET_OVERDUE` | `NotificationWorker` overdue scanner; one job per ticket (application-level dedupe) |
| `TICKET_RESOLVED` | Ticket transitioned to `RESOLVED` |
| `WEEKLY_REPORT_GENERATED` | Weekly report generated |

`TICKET_DUE_SOON` and `INTERNAL_STATUS_CHANGED` are future event types and are
not accepted or emitted by the current backend/frontend code.

### Notification statuses

`PENDING` → `SENT` (simulated delivery by worker). `FAILED` is defined but not
produced in the current simulation.

### GET /api/notifications

Lists notification job history visible to the caller.

**Permitted roles:** `PLATFORM_ADMIN` (all orgs), `COMPANY_MANAGER` (own org),
`STAFF` (own org). `CLIENT_USER` receives `403`.

```bash
curl http://localhost:8080/api/notifications \
  -H "Authorization: Bearer <token>"
```

`200 OK` response — array of notification job objects:

```json
[
  {
    "id": "b2e4f1a0-...",
    "organizationId": "00000000-0000-0000-0000-000000000002",
    "ticketId": "55229745-...",
    "reportId": null,
    "eventType": "NEW_TICKET_SUBMITTED",
    "recipientId": "00000000-0000-0000-0001-000000000002",
    "payload": null,
    "status": "SENT",
    "createdAt": "2026-06-07T10:00:00Z",
    "updatedAt": "2026-06-07T10:00:01Z"
  }
]
```

#### Permission summary for notification endpoints

| Endpoint | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| List (GET) | All orgs | Own org | Own org | `403` |

---

## Attachment metadata endpoints (Capstone 8)

All attachment endpoints require a valid bearer token. These endpoints store and
retrieve **metadata only** — no binary file upload, download, or storage occurs.
Error responses use the same `ApiError` JSON shape as other endpoints.

### POST /api/tickets/{ticketId}/attachments

Records attachment metadata for a ticket.

**Permitted roles:** `COMPANY_MANAGER` (own org), `STAFF` (own org),
`CLIENT_USER` (own tickets). `PLATFORM_ADMIN` receives `403`.

Request body:

```json
{
  "fileName": "screenshot.png",
  "contentType": "image/png",
  "sizeBytes": 102400,
  "storagePath": "uploads/acme/screenshot.png"
}
```

- `fileName` — required, non-blank string.
- `contentType` — required, non-blank string (e.g. `image/png`, `application/pdf`).
- `sizeBytes` — required, positive integer (bytes).
- `storagePath` — required, non-blank string (logical path; no actual storage takes place).

`201 Created` response:

```json
{
  "id": "a1b2c3d4-...",
  "organizationId": "00000000-0000-0000-0000-000000000002",
  "ticketId": "55229745-...",
  "uploadedById": "00000000-0000-0000-0001-000000000004",
  "uploadedByName": "Acme Client",
  "fileName": "screenshot.png",
  "contentType": "image/png",
  "sizeBytes": 102400,
  "storagePath": "uploads/acme/screenshot.png",
  "createdAt": "2026-06-07T10:05:00Z"
}
```

### GET /api/tickets/{ticketId}/attachments

Lists attachment metadata records for a ticket.

**Permitted roles:** `PLATFORM_ADMIN` (any org — view only), `COMPANY_MANAGER`
(own org), `STAFF` (own org), `CLIENT_USER` (own tickets).

```bash
curl http://localhost:8080/api/tickets/55229745-.../attachments \
  -H "Authorization: Bearer <token>"
```

`200 OK` response — array of attachment metadata objects (same shape as the
`POST` response above).

#### Permission summary for attachment endpoints

| Endpoint | PLATFORM_ADMIN | COMPANY_MANAGER | STAFF | CLIENT_USER |
|---|---|---|---|---|
| List (GET) | Any org, view only | Own org | Own org | Own tickets |
| Create (POST) | `403` | Own org | Own org | Own tickets |

---

## Planned (not implemented)

The following are planned for later milestones and are **not implemented**:

- Public self-registration and refresh tokens
- Automatic ticket triage and triage metadata
- Real email delivery (SMTP / email provider integration)
- Due-soon and internal-status notification event expansion
- Binary file upload, download, and storage
- Audit logs
