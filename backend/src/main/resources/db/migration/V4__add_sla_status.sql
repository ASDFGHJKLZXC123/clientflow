-- Capstone 5 — SLA tracking: add sla_status column to tickets.
ALTER TABLE tickets
    ADD COLUMN sla_status TEXT NOT NULL DEFAULT 'ON_TRACK'
        CHECK (sla_status IN ('ON_TRACK', 'DUE_SOON', 'OVERDUE',
                              'PAUSED_WAITING_ON_CLIENT', 'RESOLVED'));

-- Supports SLA dashboard queries: overdue/due-soon lists, org-scoped SLA views.
CREATE INDEX idx_tickets_sla_status ON tickets(sla_status);
CREATE INDEX idx_tickets_org_sla_status ON tickets(organization_id, sla_status);
