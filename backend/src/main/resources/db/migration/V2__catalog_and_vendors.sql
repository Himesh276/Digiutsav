-- V2: Dynamic Categories, Vendors, Branches, Staff, Packages, Media & Shortlists

CREATE TABLE categories (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    slug                  VARCHAR(80) NOT NULL UNIQUE,
    name                  VARCHAR(140) NOT NULL,
    name_te               VARCHAR(160),
    description           TEXT,
    icon_name             VARCHAR(64),
    default_resource_type VARCHAR(40) NOT NULL
                          CHECK (default_resource_type IN (
                              'EXCLUSIVE_VENUE', 'ROOM_INVENTORY', 'CAPACITY_SERVICE',
                              'TEAM_CREW', 'RENTAL_INVENTORY', 'VEHICLE', 'PACKAGE_SERVICE'
                          )),
    pricing_model         VARCHAR(40) NOT NULL
                          CHECK (pricing_model IN (
                              'PER_SLOT', 'PER_DAY', 'PER_NIGHT', 'PER_PLATE',
                              'PER_EVENT', 'PER_UNIT_DAY', 'PER_KM'
                          )),
    supports_multi_day    BOOLEAN NOT NULL DEFAULT TRUE,
    supports_partial_qty  BOOLEAN NOT NULL DEFAULT FALSE,
    default_buffer_mins   INT NOT NULL DEFAULT 60 CHECK (default_buffer_mins >= 0),
    cancellation_policy   JSONB NOT NULL DEFAULT '{}'::jsonb,
    sort_order            INT NOT NULL DEFAULT 100,
    active                BOOLEAN NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE category_attributes (
    id               UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    category_id      UUID NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    attribute_key    VARCHAR(80) NOT NULL,
    label            VARCHAR(120) NOT NULL,
    data_type        VARCHAR(24) NOT NULL CHECK (data_type IN ('STRING', 'NUMBER', 'BOOLEAN', 'MULTI_SELECT', 'SINGLE_SELECT')),
    options          JSONB NOT NULL DEFAULT '[]'::jsonb,
    filterable       BOOLEAN NOT NULL DEFAULT FALSE,
    required         BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order       INT NOT NULL DEFAULT 0,
    UNIQUE (category_id, attribute_key)
);

CREATE TABLE vendors (
    id                       UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    owner_user_id            UUID NOT NULL REFERENCES users (id),
    slug                     VARCHAR(140) NOT NULL UNIQUE,
    business_name            VARCHAR(200) NOT NULL,
    tagline                  VARCHAR(280),
    description              TEXT,
    primary_category_id      UUID NOT NULL REFERENCES categories (id),
    event_types              JSONB NOT NULL DEFAULT '[]'::jsonb,
    city                     VARCHAR(100) NOT NULL,
    state                    VARCHAR(100) NOT NULL DEFAULT 'Telangana',
    address_line             VARCHAR(300),
    postal_code              VARCHAR(16),
    latitude                 DECIMAL(9, 6),
    longitude                DECIMAL(9, 6),
    contact_email            VARCHAR(255),
    contact_phone            VARCHAR(32),
    website_url              VARCHAR(300),
    gstin                    VARCHAR(20),
    verification_status      VARCHAR(32) NOT NULL DEFAULT 'PENDING_REVIEW'
                             CHECK (verification_status IN ('PENDING_REVIEW', 'APPROVED', 'CHANGES_REQUESTED', 'REJECTED', 'SUSPENDED')),
    verification_notes       TEXT,
    kyc_status               VARCHAR(32) NOT NULL DEFAULT 'NOT_STARTED'
                             CHECK (kyc_status IN ('NOT_STARTED', 'SUBMITTED', 'VERIFIED', 'REJECTED')),
    payout_account_ref       VARCHAR(120),
    starting_price_paise     BIGINT NOT NULL DEFAULT 0 CHECK (starting_price_paise >= 0),
    max_guest_capacity       INT NOT NULL DEFAULT 0 CHECK (max_guest_capacity >= 0),
    amenities                JSONB NOT NULL DEFAULT '[]'::jsonb,
    custom_attributes        JSONB NOT NULL DEFAULT '{}'::jsonb,
    cover_image_url          VARCHAR(500),
    virtual_tour_url         VARCHAR(500),
    rating_avg               DECIMAL(3, 2) NOT NULL DEFAULT 0.00,
    review_count             INT NOT NULL DEFAULT 0,
    reliability_score        DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
    response_time_mins       INT,
    completed_bookings_count INT NOT NULL DEFAULT 0,
    cancellation_rate_pct    DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
    is_demo                  BOOLEAN NOT NULL DEFAULT FALSE,
    active                   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version                  BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_vendors_city_cat ON vendors (city, primary_category_id) WHERE active = TRUE;
CREATE INDEX idx_vendors_verification ON vendors (verification_status);
CREATE INDEX idx_vendors_owner ON vendors (owner_user_id);
CREATE INDEX idx_vendors_name_trgm ON vendors USING gin (business_name gin_trgm_ops);
CREATE INDEX idx_vendors_search_fts ON vendors USING gin (
    to_tsvector('english', COALESCE(business_name, '') || ' ' || COALESCE(tagline, '') || ' ' || COALESCE(description, '') || ' ' || COALESCE(city, ''))
);

CREATE TABLE vendor_categories (
    vendor_id   UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    PRIMARY KEY (vendor_id, category_id)
);

CREATE TABLE vendor_branches (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id     UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    name          VARCHAR(160) NOT NULL,
    city          VARCHAR(100) NOT NULL,
    state         VARCHAR(100) NOT NULL,
    address_line  VARCHAR(300) NOT NULL,
    postal_code   VARCHAR(16),
    latitude      DECIMAL(9, 6),
    longitude     DECIMAL(9, 6),
    phone         VARCHAR(32),
    is_primary    BOOLEAN NOT NULL DEFAULT FALSE,
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vendor_branches_vendor ON vendor_branches (vendor_id);

CREATE TABLE vendor_staff (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id     UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    user_id       UUID REFERENCES users (id),
    full_name     VARCHAR(160) NOT NULL,
    role_title    VARCHAR(100) NOT NULL,
    phone         VARCHAR(32),
    email         VARCHAR(255),
    active        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vendor_staff_vendor ON vendor_staff (vendor_id);

CREATE TABLE vendor_expenses (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id     UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    category      VARCHAR(80) NOT NULL,
    description   VARCHAR(300) NOT NULL,
    amount_paise  BIGINT NOT NULL CHECK (amount_paise > 0),
    expense_date  DATE NOT NULL,
    booking_id    UUID,
    created_by    UUID REFERENCES users (id),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vendor_expenses_vendor ON vendor_expenses (vendor_id, expense_date DESC);

CREATE TABLE service_packages (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id       UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    category_id     UUID NOT NULL REFERENCES categories (id),
    name            VARCHAR(180) NOT NULL,
    description     TEXT,
    pricing_model   VARCHAR(40) NOT NULL,
    price_paise     BIGINT NOT NULL CHECK (price_paise >= 0),
    min_guests      INT,
    max_guests      INT,
    duration_hours  INT,
    inclusions      JSONB NOT NULL DEFAULT '[]'::jsonb,
    exclusions      JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_popular      BOOLEAN NOT NULL DEFAULT FALSE,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_service_packages_vendor ON service_packages (vendor_id) WHERE active = TRUE;

CREATE TABLE vendor_media (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id     UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    media_type    VARCHAR(24) NOT NULL CHECK (media_type IN ('IMAGE', 'VIDEO', 'VIRTUAL_TOUR', 'FLOOR_PLAN', 'DOCUMENT')),
    title         VARCHAR(160),
    url           VARCHAR(600) NOT NULL,
    storage_key   VARCHAR(400),
    sort_order    INT NOT NULL DEFAULT 0,
    is_approved   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vendor_media_vendor ON vendor_media (vendor_id, sort_order);

CREATE TABLE vendor_shortlists (
    user_id    UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    vendor_id  UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    notes      VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, vendor_id)
);
