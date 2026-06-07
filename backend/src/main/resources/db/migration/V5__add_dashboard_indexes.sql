-- Dashboard query indexes: org+status for scoped open-ticket counts,
-- updated_at for recent-activity ordering, assignee+status for workload.
CREATE INDEX IF NOT EXISTS idx_tickets_org_status
    ON tickets (organization_id, status);

CREATE INDEX IF NOT EXISTS idx_tickets_updated_at
    ON tickets (updated_at DESC);

CREATE INDEX IF NOT EXISTS idx_tickets_assignee_status
    ON tickets (assignee_id, status);
