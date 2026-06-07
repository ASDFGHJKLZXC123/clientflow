# Capstone 4 — Comments and Internal Notes

**Date:** 2026-06-07  
**Milestone:** Ticket comments with CLIENT_VISIBLE / INTERNAL visibility  
**Status:** Complete and verified

---

## Role history

| Pass | Role | Summary |
|---|---|---|
| 1 | Implementer (Claude Code) | Backend migration, endpoints, service, controller, frontend apiClient and TicketDetailPage comment thread |
| 2 | Verifier (independent subagent) | Found platform-admin POST reaching DB same-org FK; backend returned 500 instead of 403 |
| 3 | Implementer fix iteration 1 (Claude Code) | Added explicit 403 for PLATFORM_ADMIN on POST /comments; added tests |
| 4 | Re-verifier (independent subagent) | All checks passed; cleared milestone |
| 5 | Product/Docs (this pass) | Documentation only; no source or test changes |

---

## What was done

### Backend

- **V3__add_ticket_comments.sql** — creates `ticket_comments` table:
  - `id UUID PRIMARY KEY`, `ticket_id`, `author_id`, `organization_id` (same-org composite FK constraints), `body TEXT NOT NULL`, `visibility TEXT NOT NULL CHECK (visibility IN ('INTERNAL', 'CLIENT_VISIBLE'))`, `created_at`, `updated_at`.
- **GET /api/tickets/{ticketId}/comments** — lists visible comments.
  - Ticket visibility check first (same rules as GET /api/tickets/{id}).
  - `CLIENT_USER`: only `CLIENT_VISIBLE` comments on their own ticket.
  - `COMPANY_MANAGER`, `STAFF`, `PLATFORM_ADMIN`: all visibility types for tickets they can read.
- **POST /api/tickets/{ticketId}/comments** — creates a comment.
  - Permitted: `COMPANY_MANAGER`, `STAFF`, `CLIENT_USER`.
  - `PLATFORM_ADMIN`: explicit `403` (fix iteration 1).
  - `CLIENT_USER` may only set `visibility = CLIENT_VISIBLE`; attempting `INTERNAL` returns `403`.
  - Blank `body` returns `400`. Invalid `visibility` value returns `400`.

### Frontend

- **apiClient** — added `CommentVisibility` enum, `CommentResponse`, `CreateCommentRequest`, `listTicketComments`, `createTicketComment`.
- **TicketDetailPage** — comment thread below ticket details:
  - Loading, error, and empty states.
  - Visibility badges (`INTERNAL` / `CLIENT_VISIBLE`).
  - Author name, role, timestamp, and body displayed per comment.
  - Manager/staff: visibility selector (INTERNAL or CLIENT_VISIBLE).
  - Client: forced CLIENT_VISIBLE; no visibility option shown.
  - Platform admin: comment thread visible; no composer rendered.

---

## Verifier findings

**First verification (before fix):**
- PLATFORM_ADMIN POST to `/api/tickets/{id}/comments` was not blocked at the service layer. The request reached the database insert, which hit the same-org composite FK constraint and returned HTTP 500 instead of a clean 403.

**Fix iteration 1:**
- `CommentService.createComment` now checks `role == PLATFORM_ADMIN` before any DB access and throws `ResponseStatusException(HttpStatus.FORBIDDEN)` → 403.
- Two tests added covering this case.

**Re-verification (after fix):**
- All 45 backend tests pass, 0 failures.
- All 37 frontend tests pass across 9 test files.
- `npm run build` passes.
- No further issues found.

---

## Test results

| Suite | Tests | Failures |
|---|---|---|
| Backend (JDK 21, `mvn test`) | 45 | 0 |
| Frontend (`npm test`) | 37 (9 files) | 0 |
| Frontend build (`npm run build`) | pass | — |

---

## Runtime verification

Runtime verification was completed against the Docker Compose stack:

- Backend: `http://127.0.0.1:8080`
- Frontend: `http://localhost:5173`
- PostgreSQL host port: `55432`

Verified infrastructure:

- Docker images rebuilt and containers restarted successfully.
- Flyway validated 3 migrations, migrated schema from version 2 to version 3,
  and applied `V3__add_ticket_comments.sql`.
- `GET /api/health` returned `200` with `status=UP`.

Verified API flow:

- `client@acme.test` created runtime ticket
  `3196953d-3705-4d9b-8ed9-1df80a4987b6`.
- `staff@acme.test` created one `INTERNAL` comment and one `CLIENT_VISIBLE`
  comment; both returned `201` with author metadata including `authorEmail`.
- `client@acme.test` listed comments and received only the `CLIENT_VISIBLE`
  comment.
- `admin@clientflow.local` listed comments and received both `CLIENT_VISIBLE`
  and `INTERNAL`.
- `client@acme.test` attempting to create `INTERNAL` returned `403`.
- `admin@clientflow.local` attempting to create any comment returned `403`.
- `client@globex.test` attempting to list Acme ticket comments returned `403`.

Verified browser/UI flow:

- Company Manager opened the runtime ticket and saw both comments, visibility
  badges, and the `CLIENT_VISIBLE` / `INTERNAL` composer controls.
- Client opened the same ticket and saw only the client-visible comment, with no
  internal note and no visibility selector.
- Platform Admin opened the same ticket and saw both comments but no composer.
- Browser console checks showed no errors during these flows.

---

## Done criteria

- [x] Internal notes hidden from CLIENT_USER at the backend query/service layer.
- [x] CLIENT_VISIBLE comments visible to both staff/managers and clients.
- [x] CLIENT_USER cannot create INTERNAL comments (403).
- [x] PLATFORM_ADMIN cannot create comments (403).
- [x] Blank body returns 400.
- [x] Invalid visibility value returns 400.
- [x] Frontend does not surface internal-only data to clients (backend filtering is authoritative).
- [x] All backend and frontend tests pass.

---

## Not built / future scope

- Weekly reports excluding internal notes (Capstone 7).
- File attachments (Capstone 8).
- SLA tracking (Capstone 5).
- Email notifications (Capstone 8).
- Testcontainers integration tests (Capstone 9).
- Rich-text comment editing.
- Comment editing or deletion.
