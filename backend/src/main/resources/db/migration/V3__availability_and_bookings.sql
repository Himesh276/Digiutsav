-- V3: Real-Time Availability Engine, Exclusion Constraints, Events & Bookings

CREATE TABLE availability_resources (
    id                     UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id              UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    branch_id              UUID REFERENCES vendor_branches (id) ON DELETE SET NULL,
    category_id            UUID NOT NULL REFERENCES categories (id),
    name                   VARCHAR(180) NOT NULL,
    resource_type          VARCHAR(40) NOT NULL
                           CHECK (resource_type IN (
                               'EXCLUSIVE_VENUE', 'ROOM_INVENTORY', 'CAPACITY_SERVICE',
                               'TEAM_CREW', 'RENTAL_INVENTORY', 'VEHICLE', 'PACKAGE_SERVICE'
                           )),
    description            TEXT,
    total_capacity         INT NOT NULL DEFAULT 1 CHECK (total_capacity >= 1),
    is_exclusive           BOOLEAN NOT NULL DEFAULT TRUE,
    seating_capacity       INT,
    dining_capacity        INT,
    unit_price_paise       BIGINT NOT NULL DEFAULT 0 CHECK (unit_price_paise >= 0),
    pricing_model          VARCHAR(40) NOT NULL DEFAULT 'PER_DAY',
    setup_buffer_minutes   INT NOT NULL DEFAULT 60 CHECK (setup_buffer_minutes >= 0),
    teardown_buffer_minutes INT NOT NULL DEFAULT 60 CHECK (teardown_buffer_minutes >= 0),
    attributes             JSONB NOT NULL DEFAULT '{}'::jsonb,
    last_confirmed_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    active                 BOOLEAN NOT NULL DEFAULT TRUE,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version                BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_resources_vendor ON availability_resources (vendor_id) WHERE active = TRUE;
CREATE INDEX idx_resources_category ON availability_resources (category_id) WHERE active = TRUE;

-- Events (multi-day event workspace with ceremonies, budget, tasks, guests, collaborators)
CREATE TABLE events (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    owner_user_id      UUID NOT NULL REFERENCES users (id),
    title              VARCHAR(200) NOT NULL,
    event_type         VARCHAR(60) NOT NULL,
    city               VARCHAR(100) NOT NULL,
    start_date         DATE NOT NULL,
    end_date           DATE NOT NULL,
    guest_count        INT NOT NULL DEFAULT 100 CHECK (guest_count >= 1),
    total_budget_paise BIGINT NOT NULL DEFAULT 0 CHECK (total_budget_paise >= 0),
    notes              TEXT,
    status             VARCHAR(32) NOT NULL DEFAULT 'PLANNING'
                       CHECK (status IN ('PLANNING', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    is_planner_managed BOOLEAN NOT NULL DEFAULT FALSE,
    client_name        VARCHAR(160),
    client_phone       VARCHAR(32),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (end_date >= start_date)
);

CREATE INDEX idx_events_owner ON events (owner_user_id);

CREATE TABLE event_ceremonies (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id      UUID NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    name          VARCHAR(160) NOT NULL,
    ceremony_date DATE NOT NULL,
    start_time    TIME,
    end_time      TIME,
    venue_notes   VARCHAR(300),
    guest_count   INT,
    sort_order    INT NOT NULL DEFAULT 0
);

CREATE TABLE event_tasks (
    id             UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id       UUID NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    title          VARCHAR(200) NOT NULL,
    description    TEXT,
    assignee_name  VARCHAR(140),
    due_date       DATE,
    priority       VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    status         VARCHAR(24) NOT NULL DEFAULT 'TODO' CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE event_expenses (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id      UUID NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    category      VARCHAR(80) NOT NULL,
    title         VARCHAR(200) NOT NULL,
    amount_paise  BIGINT NOT NULL CHECK (amount_paise > 0),
    paid_paise    BIGINT NOT NULL DEFAULT 0 CHECK (paid_paise >= 0),
    expense_date  DATE NOT NULL,
    notes         VARCHAR(300),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE event_guests (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id           UUID NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    full_name          VARCHAR(160) NOT NULL,
    phone              VARCHAR(32),
    email              VARCHAR(255),
    party_size         INT NOT NULL DEFAULT 1 CHECK (party_size >= 1),
    group_label        VARCHAR(80),
    rsvp_status        VARCHAR(24) NOT NULL DEFAULT 'PENDING' CHECK (rsvp_status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'TENTATIVE')),
    accommodation_note VARCHAR(200),
    invite_token       VARCHAR(64) UNIQUE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE event_collaborators (
    id         UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_id   UUID NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    user_id    UUID REFERENCES users (id),
    email      VARCHAR(255) NOT NULL,
    role       VARCHAR(32) NOT NULL CHECK (role IN ('CO_HOST', 'FAMILY_EDITOR', 'VIEWER', 'COORDINATOR')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (event_id, email)
);

-- Unified Bookings (online & offline share the exact same table and allocation engine)
CREATE TABLE bookings (
    id                        UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_reference         VARCHAR(40) NOT NULL UNIQUE,
    event_id                  UUID REFERENCES events (id) ON DELETE SET NULL,
    customer_user_id          UUID REFERENCES users (id),
    vendor_id                 UUID NOT NULL REFERENCES vendors (id),
    resource_id               UUID NOT NULL REFERENCES availability_resources (id),
    package_id                UUID REFERENCES service_packages (id),
    source                    VARCHAR(20) NOT NULL DEFAULT 'ONLINE' CHECK (source IN ('ONLINE', 'OFFLINE', 'PLANNER')),
    status                    VARCHAR(32) NOT NULL
                              CHECK (status IN (
                                  'REQUESTED', 'QUOTATION_ISSUED', 'AWAITING_CONFIRMATION',
                                  'TEMPORARILY_HELD', 'CONFIRMED', 'IN_PROGRESS',
                                  'COMPLETED', 'CANCELLED', 'EXPIRED', 'FAILED'
                              )),
    start_at                  TIMESTAMPTZ NOT NULL,
    end_at                    TIMESTAMPTZ NOT NULL,
    slot_label                VARCHAR(40),
    requested_quantity        INT NOT NULL DEFAULT 1 CHECK (requested_quantity >= 1),
    guest_count               INT,
    offline_customer_name     VARCHAR(160),
    offline_customer_phone    VARCHAR(32),
    vendor_amount_paise       BIGINT NOT NULL CHECK (vendor_amount_paise >= 0),
    convenience_fee_paise     BIGINT NOT NULL DEFAULT 0 CHECK (convenience_fee_paise >= 0),
    convenience_fee_gst_paise BIGINT NOT NULL DEFAULT 0 CHECK (convenience_fee_gst_paise >= 0),
    platform_fee_ex_gst_paise BIGINT NOT NULL DEFAULT 0 CHECK (platform_fee_ex_gst_paise >= 0),
    vendor_commission_paise   BIGINT NOT NULL DEFAULT 0 CHECK (vendor_commission_paise >= 0),
    total_customer_paise      BIGINT NOT NULL CHECK (total_customer_paise >= 0),
    paid_paise                BIGINT NOT NULL DEFAULT 0 CHECK (paid_paise >= 0),
    currency                  VARCHAR(3) NOT NULL DEFAULT 'INR',
    hold_expires_at           TIMESTAMPTZ,
    special_requests          TEXT,
    cancellation_reason       TEXT,
    cancelled_at              TIMESTAMPTZ,
    confirmed_at              TIMESTAMPTZ,
    contract_terms            TEXT,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version                   BIGINT NOT NULL DEFAULT 0,
    CHECK (end_at > start_at)
);

CREATE INDEX idx_bookings_customer ON bookings (customer_user_id, created_at DESC);
CREATE INDEX idx_bookings_vendor ON bookings (vendor_id, start_at DESC);
CREATE INDEX idx_bookings_status_hold ON bookings (status, hold_expires_at) WHERE status = 'TEMPORARILY_HELD';

-- Authoritative Resource Allocations table
-- Enforces ZERO overlapping bookings for exclusive resources directly in PostgreSQL via btree_gist!
CREATE TABLE resource_allocations (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    resource_id       UUID NOT NULL REFERENCES availability_resources (id) ON DELETE CASCADE,
    vendor_id         UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    booking_id        UUID REFERENCES bookings (id) ON DELETE SET NULL,
    allocation_type   VARCHAR(24) NOT NULL CHECK (allocation_type IN ('ONLINE_HOLD', 'ONLINE_BOOKING', 'OFFLINE_BOOKING', 'MAINTENANCE')),
    status            VARCHAR(20) NOT NULL CHECK (status IN ('HELD', 'CONFIRMED', 'BLOCKED', 'RELEASED', 'EXPIRED')),
    is_exclusive      BOOLEAN NOT NULL DEFAULT TRUE,
    quantity          INT NOT NULL DEFAULT 1 CHECK (quantity >= 1),
    start_at          TIMESTAMPTZ NOT NULL,
    end_at            TIMESTAMPTZ NOT NULL,
    allocation_range  TSTZRANGE NOT NULL,
    hold_expires_at   TIMESTAMPTZ,
    notes             VARCHAR(300),
    created_by        UUID REFERENCES users (id),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (end_at > start_at)
);

ALTER TABLE resource_allocations
    ADD CONSTRAINT excl_no_overlap_exclusive_allocations
    EXCLUDE USING gist (
        resource_id WITH =,
        allocation_range WITH &&
    )
    WHERE (is_exclusive = TRUE AND status IN ('HELD', 'CONFIRMED', 'BLOCKED'));

CREATE INDEX idx_allocations_resource_range ON resource_allocations USING gist (resource_id, allocation_range)
    WHERE status IN ('HELD', 'CONFIRMED', 'BLOCKED');
CREATE INDEX idx_allocations_vendor_time ON resource_allocations (vendor_id, start_at, end_at);
CREATE INDEX idx_allocations_booking ON resource_allocations (booking_id);

-- Quotation Requests & Reverse Marketplace Event Briefs
CREATE TABLE quotation_requests (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_user_id    UUID NOT NULL REFERENCES users (id),
    event_id            UUID REFERENCES events (id) ON DELETE SET NULL,
    vendor_id           UUID REFERENCES vendors (id) ON DELETE SET NULL,
    category_id         UUID NOT NULL REFERENCES categories (id),
    title               VARCHAR(200) NOT NULL,
    city                VARCHAR(100) NOT NULL,
    event_date          DATE NOT NULL,
    guest_count         INT NOT NULL CHECK (guest_count >= 1),
    budget_paise        BIGINT CHECK (budget_paise >= 0),
    requirements        TEXT NOT NULL,
    is_reverse_brief    BOOLEAN NOT NULL DEFAULT FALSE,
    status              VARCHAR(24) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'QUOTED', 'ACCEPTED', 'CLOSED', 'CANCELLED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE quotation_responses (
    id                   UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    request_id           UUID NOT NULL REFERENCES quotation_requests (id) ON DELETE CASCADE,
    vendor_id            UUID NOT NULL REFERENCES vendors (id),
    quoted_amount_paise  BIGINT NOT NULL CHECK (quoted_amount_paise > 0),
    scope_summary        TEXT NOT NULL,
    valid_until          DATE,
    status               VARCHAR(24) NOT NULL DEFAULT 'SENT' CHECK (status IN ('SENT', 'ACCEPTED', 'DECLINED', 'EXPIRED')),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
