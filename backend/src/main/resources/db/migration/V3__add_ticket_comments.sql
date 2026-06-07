-- ClientFlow Capstone 4 — ticket_comments table
-- Adds comments and internal notes for tickets. Visibility is either
-- CLIENT_VISIBLE (seen by staff and client) or INTERNAL (staff/manager only).

-- A composite unique key on tickets(id, organization_id) lets ticket_comments
-- reference both columns via a composite FK, enforcing same-org at DB level.
ALTER TABLE tickets
    ADD CONSTRAINT tickets_id_organization_id_key UNIQUE (id, organization_id);

-- Comments / internal notes --------------------------------------------------
CREATE TABLE ticket_comments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id       UUID NOT NULL,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    author_id       UUID NOT NULL,
    visibility      TEXT NOT NULL
                        CHECK (visibility IN ('INTERNAL', 'CLIENT_VISIBLE')),
    body            TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Composite FK: ticket must belong to the comment's organization.
    CONSTRAINT fk_comments_ticket_same_org
        FOREIGN KEY (ticket_id, organization_id)
        REFERENCES tickets(id, organization_id),
    -- Composite FK: author must belong to the comment's organization.
    CONSTRAINT fk_comments_author_same_org
        FOREIGN KEY (author_id, organization_id)
        REFERENCES users(id, organization_id)
);

CREATE INDEX idx_ticket_comments_ticket_id       ON ticket_comments(ticket_id);
CREATE INDEX idx_ticket_comments_organization_id ON ticket_comments(organization_id);
CREATE INDEX idx_ticket_comments_author_id       ON ticket_comments(author_id);
