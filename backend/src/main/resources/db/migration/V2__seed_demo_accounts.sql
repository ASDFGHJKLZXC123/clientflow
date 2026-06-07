-- ClientFlow Capstone 2 — Demo account seed data
-- Seeds three demo organizations and their users with deterministic UUIDs.
-- Idempotent: re-running is a no-op via ON CONFLICT on the unique keys
-- (organizations.slug, users.email). Password for every demo user is
-- 'Password123!', hashed with bcrypt via pgcrypto (enabled in V1).

-- Organizations -------------------------------------------------------------
INSERT INTO organizations (id, name, slug, status) VALUES
    ('00000000-0000-0000-0000-000000000001', 'ClientFlow Platform', 'clientflow-platform', 'ACTIVE'),
    ('00000000-0000-0000-0000-000000000002', 'Acme Consulting',     'acme',                'ACTIVE'),
    ('00000000-0000-0000-0000-000000000003', 'Globex Support',      'globex',              'ACTIVE')
ON CONFLICT (slug) DO NOTHING;

-- Users ---------------------------------------------------------------------
-- organization_id values reference the deterministic organization UUIDs above.
INSERT INTO users (id, organization_id, email, password_hash, full_name, role, status) VALUES
    ('00000000-0000-0000-0001-000000000001', '00000000-0000-0000-0000-000000000001',
        'admin@clientflow.local', crypt('Password123!', gen_salt('bf', 10)), 'Platform Admin', 'PLATFORM_ADMIN',  'ACTIVE'),
    ('00000000-0000-0000-0001-000000000002', '00000000-0000-0000-0000-000000000002',
        'manager@acme.test',      crypt('Password123!', gen_salt('bf', 10)), 'Acme Manager',   'COMPANY_MANAGER', 'ACTIVE'),
    ('00000000-0000-0000-0001-000000000003', '00000000-0000-0000-0000-000000000002',
        'staff@acme.test',        crypt('Password123!', gen_salt('bf', 10)), 'Acme Staff',     'STAFF',           'ACTIVE'),
    ('00000000-0000-0000-0001-000000000004', '00000000-0000-0000-0000-000000000002',
        'client@acme.test',       crypt('Password123!', gen_salt('bf', 10)), 'Acme Client',    'CLIENT_USER',     'ACTIVE'),
    ('00000000-0000-0000-0001-000000000005', '00000000-0000-0000-0000-000000000003',
        'manager@globex.test',    crypt('Password123!', gen_salt('bf', 10)), 'Globex Manager', 'COMPANY_MANAGER', 'ACTIVE'),
    ('00000000-0000-0000-0001-000000000006', '00000000-0000-0000-0000-000000000003',
        'staff@globex.test',      crypt('Password123!', gen_salt('bf', 10)), 'Globex Staff',   'STAFF',           'ACTIVE'),
    ('00000000-0000-0000-0001-000000000007', '00000000-0000-0000-0000-000000000003',
        'client@globex.test',     crypt('Password123!', gen_salt('bf', 10)), 'Globex Client',  'CLIENT_USER',     'ACTIVE')
ON CONFLICT (email) DO NOTHING;
