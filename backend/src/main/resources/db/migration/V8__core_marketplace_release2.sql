-- V8: DIGIUTSAV Core Marketplace Release 2 (Phases 0-8 + 6A.03, Vendor-Confirmed Reservations)
-- Additive & non-destructive migration preserving all V1-V7 data and constraints.

-- 1. Brand rename & operational emergency controls (0.11, 7.03, 7.12)
UPDATE platform_config SET config_value = 'DIGIUTSAV', updated_at = NOW() WHERE config_key = 'brand_name';

INSERT INTO platform_config (config_key, config_value, value_type, description, is_public) VALUES
  ('payments_enabled', 'false', 'BOOLEAN', 'Keep online payment collection disabled in Vendor-Confirmed Reservations release', TRUE),
  ('pause_new_holds', 'false', 'BOOLEAN', 'Emergency operator switch to pause new temporary reservation holds', TRUE),
  ('pause_new_enquiries', 'false', 'BOOLEAN', 'Emergency operator switch to pause new customer enquiries', TRUE),
  ('pause_outgoing_notifications', 'false', 'BOOLEAN', 'Emergency operator switch to pause outgoing notifications', FALSE),
  ('stale_calendar_hours', '72', 'INTEGER', 'Hours after last vendor verification before calendar becomes unverified/stale', TRUE),
  ('confirmation_mode', 'VENDOR_APPROVED', 'STRING', 'Current confirmation method (no payment collection)', TRUE)
ON CONFLICT (config_key) DO NOTHING;

-- 2. Phase 1: Notification preferences & single-use expiring staff invitations (1.05, 1.07, 7.10)
CREATE TABLE IF NOT EXISTS user_notification_preferences (
    user_id            UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    in_app_enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    email_enabled      BOOLEAN NOT NULL DEFAULT FALSE,
    reminders_enabled  BOOLEAN NOT NULL DEFAULT TRUE,
    marketing_enabled  BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS vendor_staff_invitations (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id       UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    contact_email   VARCHAR(255) NOT NULL,
    role_title      VARCHAR(80) NOT NULL DEFAULT 'STAFF',
    token_hash      VARCHAR(64) NOT NULL UNIQUE,
    status          VARCHAR(24) NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED')),
    invited_by      UUID NOT NULL REFERENCES users (id),
    accepted_by     UUID REFERENCES users (id),
    expires_at      TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_staff_invites_vendor ON vendor_staff_invitations (vendor_id, status);

-- 3. Phase 2: Resumable onboarding drafts, private documents, publish toggle, branches (2.01-2.12)
ALTER TABLE vendors
    ADD COLUMN IF NOT EXISTS legal_name             VARCHAR(220),
    ADD COLUMN IF NOT EXISTS is_published           BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS enquiries_paused       BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS service_coverage_areas JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS suspension_reason      TEXT,
    ADD COLUMN IF NOT EXISTS submitted_revision     INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS published_revision     INT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS vendor_application_revisions (
    id               UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id        UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    revision_number  INT NOT NULL,
    snapshot_json    JSONB NOT NULL,
    status           VARCHAR(32) NOT NULL
                     CHECK (status IN ('SUBMITTED', 'APPROVED', 'CHANGES_REQUESTED', 'REJECTED', 'WITHDRAWN')),
    submitted_by     UUID REFERENCES users (id),
    reviewed_by      UUID REFERENCES users (id),
    review_reason    TEXT,
    submitted_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_at      TIMESTAMPTZ,
    UNIQUE (vendor_id, revision_number)
);

CREATE TABLE IF NOT EXISTS vendor_documents (
    id               UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id        UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    document_type    VARCHAR(60) NOT NULL,
    original_name    VARCHAR(255) NOT NULL,
    content_type     VARCHAR(120) NOT NULL,
    size_bytes       BIGINT NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 10485760),
    storage_key      VARCHAR(400) NOT NULL,
    status           VARCHAR(28) NOT NULL DEFAULT 'PENDING'
                     CHECK (status IN ('PENDING', 'ACCEPTED', 'CORRECTION_NEEDED')),
    reviewer_note    TEXT,
    uploaded_by      UUID REFERENCES users (id),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_vendor_docs_vendor ON vendor_documents (vendor_id);

ALTER TABLE vendor_branches
    ADD COLUMN IF NOT EXISTS timezone      VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    ADD COLUMN IF NOT EXISTS directions    TEXT,
    ADD COLUMN IF NOT EXISTS opening_hours JSONB NOT NULL DEFAULT '{}'::jsonb;

-- Quote-only packages never show a misleading zero price (2.08)
ALTER TABLE service_packages
    ALTER COLUMN price_paise DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS is_quote_only  BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS terms_version  INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS extras         JSONB NOT NULL DEFAULT '[]'::jsonb;

-- 4. Phase 3A & 3B: Layouts, shared/partitioned spaces, stock revisions, schedules, lifecycle, freshness, revision (3A.01-3B.12)
ALTER TABLE availability_resources
    ADD COLUMN IF NOT EXISTS parent_resource_id UUID REFERENCES availability_resources (id),
    ADD COLUMN IF NOT EXISTS lifecycle_status   VARCHAR(24) NOT NULL DEFAULT 'ACTIVE'
                                                CHECK (lifecycle_status IN ('ACTIVE', 'INACTIVE', 'RETIRED')),
    ADD COLUMN IF NOT EXISTS retired_after      TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS standing_capacity  INT,
    ADD COLUMN IF NOT EXISTS last_verified_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS revision           BIGINT NOT NULL DEFAULT 1;

CREATE TABLE IF NOT EXISTS resource_layouts (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    resource_id       UUID NOT NULL REFERENCES availability_resources (id) ON DELETE CASCADE,
    name              VARCHAR(120) NOT NULL,
    style             VARCHAR(40) NOT NULL CHECK (style IN ('THEATRE', 'BANQUET', 'CLASSROOM', 'CLUSTER', 'RECEPTION', 'MANDAPAM', 'OPEN_LAWN')),
    seated_capacity   INT NOT NULL CHECK (seated_capacity >= 0),
    standing_capacity INT NOT NULL DEFAULT 0 CHECK (standing_capacity >= 0),
    accessible        BOOLEAN NOT NULL DEFAULT FALSE,
    active            BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (resource_id, name)
);

CREATE TABLE IF NOT EXISTS resource_stock_revisions (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    resource_id     UUID NOT NULL REFERENCES availability_resources (id) ON DELETE CASCADE,
    previous_stock  INT NOT NULL,
    new_stock       INT NOT NULL CHECK (new_stock >= 0),
    reason          VARCHAR(400) NOT NULL,
    effective_date  DATE,
    changed_by      UUID REFERENCES users (id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS resource_schedule_templates (
    id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    resource_id  UUID NOT NULL REFERENCES availability_resources (id) ON DELETE CASCADE,
    day_of_week  INT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    is_open      BOOLEAN NOT NULL DEFAULT TRUE,
    open_time    TIME NOT NULL DEFAULT '06:00',
    close_time   TIME NOT NULL DEFAULT '23:00',
    UNIQUE (resource_id, day_of_week)
);

CREATE TABLE IF NOT EXISTS resource_schedule_overrides (
    id             UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    resource_id    UUID NOT NULL REFERENCES availability_resources (id) ON DELETE CASCADE,
    override_date  DATE NOT NULL,
    is_closed      BOOLEAN NOT NULL DEFAULT TRUE,
    open_time      TIME,
    close_time     TIME,
    reason         VARCHAR(300),
    UNIQUE (resource_id, override_date)
);

-- Separate customer-displayed event window vs buffered occupied allocation_range (3B.08)
ALTER TABLE resource_allocations
    ADD COLUMN IF NOT EXISTS requested_start_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS requested_end_at   TIMESTAMPTZ;

UPDATE resource_allocations
SET requested_start_at = start_at, requested_end_at = end_at
WHERE requested_start_at IS NULL;

-- 5. Phase 5A & 6A.03: Enquiries, threaded replies, immutable versioned itemized quotes
CREATE TABLE IF NOT EXISTS enquiries (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    enquiry_reference   VARCHAR(40) NOT NULL UNIQUE,
    client_request_id   VARCHAR(120) UNIQUE,
    event_id            UUID REFERENCES events (id) ON DELETE SET NULL,
    customer_user_id    UUID NOT NULL REFERENCES users (id),
    vendor_id           UUID NOT NULL REFERENCES vendors (id),
    branch_id           UUID REFERENCES vendor_branches (id),
    resource_id         UUID REFERENCES availability_resources (id),
    event_start_at      TIMESTAMPTZ NOT NULL,
    event_end_at        TIMESTAMPTZ NOT NULL,
    slot_label          VARCHAR(40),
    room_quantity       INT NOT NULL DEFAULT 0 CHECK (room_quantity >= 0),
    guest_count         INT NOT NULL CHECK (guest_count >= 1),
    notes               TEXT,
    status              VARCHAR(28) NOT NULL DEFAULT 'SENT'
                        CHECK (status IN ('SENT', 'VIEWED', 'REPLIED', 'QUOTED', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'CLOSED')),
    decline_reason      TEXT,
    viewed_at           TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (event_end_at > event_start_at)
);

CREATE INDEX IF NOT EXISTS idx_enquiries_vendor_status ON enquiries (vendor_id, status, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_enquiries_customer ON enquiries (customer_user_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS enquiry_messages (
    id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    enquiry_id   UUID NOT NULL REFERENCES enquiries (id) ON DELETE CASCADE,
    sender_id    UUID NOT NULL REFERENCES users (id),
    visibility   VARCHAR(20) NOT NULL CHECK (visibility IN ('PUBLIC_REPLY', 'INTERNAL_NOTE')),
    body         TEXT NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_enquiry_messages_enquiry ON enquiry_messages (enquiry_id, created_at ASC);

CREATE TABLE IF NOT EXISTS quotes (
    id                   UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    quote_reference      VARCHAR(40) NOT NULL UNIQUE,
    enquiry_id           UUID NOT NULL REFERENCES enquiries (id) ON DELETE CASCADE,
    vendor_id            UUID NOT NULL REFERENCES vendors (id),
    customer_user_id     UUID NOT NULL REFERENCES users (id),
    version_number       INT NOT NULL CHECK (version_number >= 1),
    status               VARCHAR(24) NOT NULL DEFAULT 'SENT'
                         CHECK (status IN ('DRAFT', 'SENT', 'SUPERSEDED', 'ACCEPTED', 'DECLINED', 'EXPIRED')),
    event_start_at       TIMESTAMPTZ NOT NULL,
    event_end_at         TIMESTAMPTZ NOT NULL,
    valid_until          TIMESTAMPTZ NOT NULL,
    subtotal_paise       BIGINT NOT NULL CHECK (subtotal_paise >= 0),
    has_unknown_charges  BOOLEAN NOT NULL DEFAULT FALSE,
    exclusions_summary   TEXT,
    cancellation_terms   TEXT,
    change_summary       TEXT,
    currency             VARCHAR(3) NOT NULL DEFAULT 'INR',
    created_by           UUID REFERENCES users (id),
    accepted_at          TIMESTAMPTZ,
    superseded_by_id     UUID REFERENCES quotes (id),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (enquiry_id, version_number)
);

CREATE INDEX IF NOT EXISTS idx_quotes_enquiry ON quotes (enquiry_id, version_number DESC);

CREATE TABLE IF NOT EXISTS quote_line_items (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    quote_id          UUID NOT NULL REFERENCES quotes (id) ON DELETE CASCADE,
    item_type         VARCHAR(32) NOT NULL CHECK (item_type IN ('HALL_RENT', 'ROOM_NIGHT', 'EXTRA', 'EXCLUSION', 'UNKNOWN_CHARGE')),
    resource_id       UUID REFERENCES availability_resources (id),
    label             VARCHAR(220) NOT NULL,
    quantity          INT NOT NULL DEFAULT 1 CHECK (quantity >= 1),
    nights            INT NOT NULL DEFAULT 1 CHECK (nights >= 1),
    computed_units    INT NOT NULL DEFAULT 1 CHECK (computed_units >= 1),
    unit_price_paise  BIGINT CHECK (unit_price_paise >= 0),
    line_total_paise  BIGINT NOT NULL DEFAULT 0 CHECK (line_total_paise >= 0),
    price_basis       VARCHAR(32) NOT NULL DEFAULT 'PER_EVENT',
    sort_order        INT NOT NULL DEFAULT 0
);

-- 6. Phase 5B: Idempotent holds, vendor decision audit, cancellation workflow, booking history
ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS client_request_id      VARCHAR(120),
    ADD COLUMN IF NOT EXISTS event_name             VARCHAR(200),
    ADD COLUMN IF NOT EXISTS decision_reason        TEXT,
    ADD COLUMN IF NOT EXISTS decided_by             UUID REFERENCES users (id),
    ADD COLUMN IF NOT EXISTS decided_at             TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS accepted_quote_id      UUID REFERENCES quotes (id),
    ADD COLUMN IF NOT EXISTS accepted_quote_version INT,
    ADD COLUMN IF NOT EXISTS cancellation_status    VARCHAR(28) NOT NULL DEFAULT 'NONE'
                                                    CHECK (cancellation_status IN ('NONE', 'REQUESTED', 'APPROVED', 'REJECTED'));

CREATE UNIQUE INDEX IF NOT EXISTS uq_bookings_client_request_id
    ON bookings (client_request_id) WHERE client_request_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS booking_history (
    id             UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id     UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    actor_id       UUID REFERENCES users (id),
    actor_role     VARCHAR(64),
    event_type     VARCHAR(48) NOT NULL,
    from_status    VARCHAR(32),
    to_status      VARCHAR(32),
    reason         TEXT,
    visibility     VARCHAR(20) NOT NULL DEFAULT 'PUBLIC' CHECK (visibility IN ('PUBLIC', 'INTERNAL')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_booking_history_booking ON booking_history (booking_id, created_at ASC);

-- 7. Phase 7: Cities registry, support ticket threads, in-app notifications
CREATE TABLE IF NOT EXISTS cities (
    slug        VARCHAR(80) PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    state       VARCHAR(120) NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order  INT NOT NULL DEFAULT 100
);

INSERT INTO cities (slug, name, state, active, sort_order) VALUES
  ('hyderabad', 'Hyderabad', 'Telangana', TRUE, 1),
  ('vijayawada', 'Vijayawada', 'Andhra Pradesh', TRUE, 2),
  ('visakhapatnam', 'Visakhapatnam', 'Andhra Pradesh', TRUE, 3),
  ('warangal', 'Warangal', 'Telangana', TRUE, 4),
  ('bengaluru', 'Bengaluru', 'Karnataka', TRUE, 5)
ON CONFLICT (slug) DO NOTHING;

CREATE TABLE IF NOT EXISTS support_tickets (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    ticket_reference  VARCHAR(40) NOT NULL UNIQUE,
    booking_id        UUID REFERENCES bookings (id),
    created_by        UUID NOT NULL REFERENCES users (id),
    assigned_to       UUID REFERENCES users (id),
    category          VARCHAR(48) NOT NULL,
    priority          VARCHAR(16) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    subject           VARCHAR(200) NOT NULL,
    status            VARCHAR(24) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ASSIGNED', 'ESCALATED', 'RESOLVED', 'CLOSED')),
    due_at            TIMESTAMPTZ,
    resolution_text   TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS support_ticket_messages (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    ticket_id   UUID NOT NULL REFERENCES support_tickets (id) ON DELETE CASCADE,
    sender_id   UUID NOT NULL REFERENCES users (id),
    visibility  VARCHAR(20) NOT NULL CHECK (visibility IN ('PUBLIC_REPLY', 'INTERNAL_NOTE')),
    body        TEXT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS in_app_notifications (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id       UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    dedupe_key    VARCHAR(160) UNIQUE,
    category      VARCHAR(48) NOT NULL,
    title         VARCHAR(180) NOT NULL,
    body          VARCHAR(500) NOT NULL,
    link_url      VARCHAR(300),
    is_read       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_unread ON in_app_notifications (user_id, is_read, created_at DESC);
