-- Capstone 8 — Notification jobs and attachment metadata.

CREATE TABLE notification_jobs (
    id               UUID        NOT NULL PRIMARY KEY,
    organization_id  UUID        NOT NULL REFERENCES organizations(id),
    event_type       VARCHAR(64) NOT NULL,
    status           VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    recipient_id     UUID,
    ticket_id        UUID        REFERENCES tickets(id),
    report_id        UUID        REFERENCES weekly_reports(id),
    payload          TEXT,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_notification_jobs_org    ON notification_jobs(organization_id);
CREATE INDEX idx_notification_jobs_status ON notification_jobs(status);

CREATE TABLE attachments (
    id               UUID        NOT NULL PRIMARY KEY,
    organization_id  UUID        NOT NULL REFERENCES organizations(id),
    ticket_id        UUID        NOT NULL REFERENCES tickets(id),
    uploaded_by_id   UUID        NOT NULL REFERENCES users(id),
    file_name        TEXT        NOT NULL,
    content_type     TEXT        NOT NULL,
    size_bytes       BIGINT      NOT NULL,
    storage_path     TEXT        NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_attachments_ticket ON attachments(ticket_id);
CREATE INDEX idx_attachments_org    ON attachments(organization_id);
