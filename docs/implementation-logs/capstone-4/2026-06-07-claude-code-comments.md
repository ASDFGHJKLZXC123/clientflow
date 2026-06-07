# Implementation Log — Capstone 4: Comments & Internal Notes

**Date:** 2026-06-07  
**Author:** Claude Code  
**Milestone:** Capstone 4 — backend/data slice for ticket comments

---

## What Was Done

Implemented the full backend for ticket comments and internal notes:

1. **Flyway V3 migration** (`V3__add_ticket_comments.sql`)
   - Adds `UNIQUE (id, organization_id)` to `tickets` to enable composite FK enforcement.
   - Creates `ticket_comments` table with `id`, `ticket_id`, `organization_id`, `author_id`, `visibility` (CHECK IN `INTERNAL`/`CLIENT_VISIBLE`), `body`, `created_at`, `updated_at`.
   - Composite FK `fk_comments_ticket_same_org` from `(ticket_id, organization_id)` → `tickets(id, organization_id)`.
   - Composite FK `fk_comments_author_same_org` from `(author_id, organization_id)` → `users(id, organization_id)`.

2. **CommentVisibility** enum — `INTERNAL`, `CLIENT_VISIBLE`.

3. **TicketComment** entity — JPA entity mapping to `ticket_comments`.

4. **TicketCommentRepository** — `findByTicketIdWithAuthor` and `findByTicketIdAndVisibilityWithAuthor` JPQL queries.

5. **DTOs** — `CreateCommentRequest` (body, visibility), `CommentResponse` (id, ticketId, author id/name/email/role, visibility, body, createdAt, updatedAt).

6. **CommentService** — `createComment` and `listComments`. Enforces:
   - `CLIENT_USER` cannot create `INTERNAL` comments (403).
   - `CLIENT_USER` GET returns only `CLIENT_VISIBLE` comments.
   - Staff/manager/platform admin see all comments on accessible tickets.
   - Cross-org access denied (403) for both read and write.

7. **TicketController** — Added `GET /api/tickets/{ticketId}/comments` and `POST /api/tickets/{ticketId}/comments` endpoints, injecting `CommentService`.

8. **CommentFlowTest** — 11 integration tests covering all required scenarios.

---

## Files Changed

- `src/main/resources/db/migration/V3__add_ticket_comments.sql` (new)
- `src/main/java/com/clientflow/tickets/CommentVisibility.java` (new)
- `src/main/java/com/clientflow/tickets/TicketComment.java` (new)
- `src/main/java/com/clientflow/tickets/TicketCommentRepository.java` (new)
- `src/main/java/com/clientflow/tickets/dto/CreateCommentRequest.java` (new)
- `src/main/java/com/clientflow/tickets/dto/CommentResponse.java` (new)
- `src/main/java/com/clientflow/tickets/CommentService.java` (new)
- `src/main/java/com/clientflow/tickets/TicketController.java` (modified — added comment endpoints and CommentService injection)
- `src/test/java/com/clientflow/tickets/CommentFlowTest.java` (new)

---

## Verification Commands Run

```
mvn test -Dspring.profiles.active=test -Djava.version=17
```

---

## Successful Checks

- All 43 tests pass: 11 CommentFlowTest + 16 TicketFlowTest + 8 AuthFlowTest + 1 HealthControllerTest + remaining context tests.
- BUILD SUCCESS.

---

## Failed Checks

None.

---

## Known Risks

- Java 21 is required by pom.xml but only Java 17 is available in the sandbox. Tests ran with `-Djava.version=17` override. Production compilation must use Java 21.

---

## Final Status

**COMPLETE** — all new and existing tests pass.
