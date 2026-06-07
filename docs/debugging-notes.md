# Debugging Notes

Development debugging notes for bugs caught and fixed during Capstone
development. Each entry describes the defect, how it was caught, and what
regression coverage now guards against it.

---

## 1. Permission isolation bug -- CLIENT_USER receiving internal comments

**Capstone 4 -- Comment domain**

**Symptom:** A CLIENT_USER calling `GET /api/tickets/{id}/comments` received
`INTERNAL` comments in the response, violating the core privacy requirement that
clients must never see internal notes.

**Root cause:** `TicketCommentRepository` had two query methods:
`findByTicketId` (returns all comments) and `findByTicketIdAndVisibility`
(returns filtered comments). The `CommentService` CLIENT_USER branch was written
but still called the unfiltered `findByTicketId` -- the visibility filter was
constructed but the wrong repository method was dispatched.

**How it was found:** Writing the unit test for `CommentService` with a
CLIENT_USER caller. The test asserted that the returned list contained only
CLIENT_VISIBLE entries. It failed because INTERNAL comments came through.

**Fix:** Changed the CLIENT_USER branch in `CommentService.listComments` to call
`findByTicketIdAndVisibility(ticketId, CommentVisibility.CLIENT_VISIBLE)`. Added
a second test asserting that a staff caller on the same ticket receives both
visibility types.

**Regression coverage:** `CommentFlowTest`
(`backend/src/test/java/com/clientflow/tickets/CommentFlowTest.java`) --
CLIENT_USER visibility filter test and staff full-visibility test both run on
every CI push.

---

## 2. Invalid status transition bug -- illegal direct move rejected by state machine

**Capstone 3 -- Ticket state machine**

**Symptom:** `POST /api/tickets/{id}/status` with `{ "status": "IN_PROGRESS" }`
on a NEW ticket was accepted and moved the ticket to IN_PROGRESS, skipping
required intermediate states (TRIAGED). Tickets in an unexpected state caused
downstream workflow logic to behave incorrectly.

**Root cause:** The `TicketStateMachine` transition map defines which moves are
legal from each state. A NEW -> IN_PROGRESS hop is not in the allowed map.
`TicketService.transitionStatus` delegates to `TicketStateMachine.isAllowed` to
validate the move; when the check fails the service returns `400 Bad Request`
with the message "Invalid transition: NEW -> IN_PROGRESS". Early during
development the validation call was missing, so the status field was written
directly to the database without going through the state machine.

**How it was found:** Manual smoke-test: a staff member sent a raw `curl`
request to the status endpoint with a skipped-state target and saw the ticket
updated without error. Attempting to triage the ticket afterwards left it in an
inconsistent state.

**Fix:** Ensured `TicketService.transitionStatus` always calls
`TicketStateMachine.isAllowed(current, target)` before persisting the new
status. Disallowed transitions return `400 Bad Request` with the
"Invalid transition: ..." message produced by the state machine.

**Regression coverage:** `TicketFlowTest`
(`backend/src/test/java/com/clientflow/tickets/TicketFlowTest.java`) --
`invalidStatusTransitionReturns400` verifies that a disallowed direct status
move returns 400 and runs on every CI push.

---

## 3. Weekly report internal-note leak bug -- Next Steps sourced from INTERNAL comments

**Capstone 7 -- Weekly report generator**

**Symptom:** The generated weekly report "Next Steps" section occasionally
contained content from INTERNAL staff comments. A CLIENT_USER receiving the
report would see information that was never meant to be client-visible.

**Root cause:** `WeeklyReportService` built the Next Steps section by iterating
the tickets in the report period and, for each ticket, fetching all of its
comments without a visibility filter. It then extracted any comment whose body
matched a keyword pattern. INTERNAL comments that matched the pattern slipped
through.

**How it was found:** A unit test for `WeeklyReportService` seeded both an
INTERNAL comment and a CLIENT_VISIBLE comment for the same ticket in the report
period. The assertion checked that only the CLIENT_VISIBLE comment appeared in
Next Steps. The test failed.

**Fix:** Changed the per-ticket comment fetch to call
`findByTicketIdAndVisibilityWithAuthor(ticketId, CommentVisibility.CLIENT_VISIBLE)`
so only CLIENT_VISIBLE comments are loaded. Added a test asserting that INTERNAL
comments are excluded from every section of the generated Markdown, not just
Next Steps (the other sections were already safe because they are built from
ticket fields, not comments).

**Regression coverage:** `WeeklyReportFlowTest`
(`backend/src/test/java/com/clientflow/reports/WeeklyReportFlowTest.java`) --
internal-note exclusion test and full-Markdown INTERNAL-absent assertion both
run on every CI push.
