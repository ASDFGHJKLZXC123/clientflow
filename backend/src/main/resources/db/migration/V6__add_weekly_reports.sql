-- Capstone 7 — Weekly client report generator.
CREATE TABLE weekly_reports (
    id               UUID        NOT NULL PRIMARY KEY,
    organization_id  UUID        NOT NULL REFERENCES organizations(id),
    client_id        UUID        NOT NULL REFERENCES users(id),
    generated_by_id  UUID        NOT NULL REFERENCES users(id),
    period_start     DATE        NOT NULL,
    period_end       DATE        NOT NULL,
    title            TEXT        NOT NULL,
    content_markdown TEXT        NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_weekly_reports_org ON weekly_reports(organization_id);
CREATE INDEX idx_weekly_reports_client ON weekly_reports(client_id);
