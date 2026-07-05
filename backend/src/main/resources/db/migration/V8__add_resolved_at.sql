-- Phase 1.3 — add an explicit resolved_at timestamp to tickets.
--
-- Resolution metrics previously used updated_at as a proxy for when a ticket
-- was resolved, so any post-resolution edit skewed averageResolutionHours and
-- the resolvedThisWeek / per-assignee resolution averages. resolved_at is stamped
-- once, when a ticket transitions into RESOLVED, and preserved through the
-- RESOLVED -> CLOSED transition.

ALTER TABLE tickets
    ADD COLUMN resolved_at TIMESTAMPTZ;

-- Backfill: for tickets already in a terminal state, seed resolved_at from
-- updated_at so historical resolution metrics remain populated. This is a
-- best-effort proxy for pre-existing rows only; new resolutions stamp the exact
-- transition time.
UPDATE tickets
SET resolved_at = updated_at
WHERE status IN ('RESOLVED', 'CLOSED')
  AND resolved_at IS NULL;

-- Supports resolvedThisWeek / average-resolution dashboard queries.
CREATE INDEX idx_tickets_resolved_at ON tickets(resolved_at);
