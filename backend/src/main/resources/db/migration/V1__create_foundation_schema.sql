-- ClientFlow Capstone 1 — Foundation schema
-- Creates the core organizations, users, and tickets tables.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Organizations -------------------------------------------------------------
CREATE TABLE organizations (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name       TEXT NOT NULL,
    slug       TEXT NOT NULL UNIQUE,
    status     TEXT NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Users ---------------------------------------------------------------------
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    email           TEXT NOT NULL UNIQUE,
    password_hash   TEXT NOT NULL,
    full_name       TEXT NOT NULL,
    role            TEXT NOT NULL
                        CHECK (role IN ('PLATFORM_ADMIN', 'COMPANY_MANAGER', 'STAFF', 'CLIENT_USER')),
    status          TEXT NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'INVITED', 'DISABLED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Composite unique key on (id, organization_id). `id` alone is already
    -- unique (PK); this lets tickets reference (user, organization) together
    -- via a composite foreign key to enforce same-organization links.
    CONSTRAINT users_id_organization_id_key UNIQUE (id, organization_id)
);

-- Tickets -------------------------------------------------------------------
CREATE TABLE tickets (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id),
    -- client_id / assignee_id are validated by composite foreign keys below,
    -- not by standalone REFERENCES users(id), so that the referenced user must
    -- live in the ticket's organization (no cross-organization links).
    client_id           UUID NOT NULL,
    assignee_id         UUID,
    title               TEXT NOT NULL,
    description         TEXT,
    category            TEXT NOT NULL
                            CHECK (category IN ('BUG', 'FEATURE_REQUEST', 'BILLING', 'SUPPORT', 'ONBOARDING', 'GENERAL')),
    priority            TEXT NOT NULL DEFAULT 'MEDIUM'
                            CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    status              TEXT NOT NULL DEFAULT 'NEW'
                            CHECK (status IN ('NEW', 'TRIAGED', 'ASSIGNED', 'IN_PROGRESS',
                                              'WAITING_ON_CLIENT', 'BLOCKED', 'READY_FOR_REVIEW',
                                              'RESOLVED', 'CLOSED')),
    first_response_due_at TIMESTAMPTZ,
    resolution_due_at     TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Same-organization enforcement: the client (and assignee, when set) must
    -- belong to the ticket's organization. The composite FK targets the
    -- users(id, organization_id) unique key. Default MATCH SIMPLE means the
    -- assignee constraint is skipped while assignee_id is NULL, preserving an
    -- unassigned (nullable) assignee.
    CONSTRAINT fk_tickets_client_same_org
        FOREIGN KEY (client_id, organization_id)
        REFERENCES users(id, organization_id),
    CONSTRAINT fk_tickets_assignee_same_org
        FOREIGN KEY (assignee_id, organization_id)
        REFERENCES users(id, organization_id)
);

-- Indexes -------------------------------------------------------------------
-- User lookups by organization.
CREATE INDEX idx_users_organization_id ON users(organization_id);

-- Ticket lookups by org, client, and assignee.
CREATE INDEX idx_tickets_organization_id ON tickets(organization_id);
CREATE INDEX idx_tickets_client_id ON tickets(client_id);
CREATE INDEX idx_tickets_assignee_id ON tickets(assignee_id);

-- Workflow / queue lookups by status (scoped to org) and assignee+status.
CREATE INDEX idx_tickets_org_status ON tickets(organization_id, status);
CREATE INDEX idx_tickets_assignee_status ON tickets(assignee_id, status);

-- SLA monitoring.
CREATE INDEX idx_tickets_first_response_due_at ON tickets(first_response_due_at);
CREATE INDEX idx_tickets_resolution_due_at ON tickets(resolution_due_at);
