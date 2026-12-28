-- V5: SaaS Subscriptions, Sponsored Ad Campaigns, Verified Reviews, Disputes & Notifications

CREATE TABLE subscription_plans (
    code                VARCHAR(40) PRIMARY KEY,
    name                VARCHAR(100) NOT NULL,
    description         VARCHAR(400),
    monthly_price_paise BIGINT NOT NULL CHECK (monthly_price_paise >= 0),
    annual_price_paise  BIGINT NOT NULL CHECK (annual_price_paise >= 0),
    max_resources       INT NOT NULL DEFAULT 5,
    max_branches        INT NOT NULL DEFAULT 1,
    entitlements        JSONB NOT NULL DEFAULT '[]'::jsonb,
    sort_order          INT NOT NULL DEFAULT 0,
    active              BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE subscription_coupons (
    code               VARCHAR(40) PRIMARY KEY,
    discount_pct       INT NOT NULL CHECK (discount_pct BETWEEN 1 AND 100),
    max_redemptions    INT,
    redeemed_count     INT NOT NULL DEFAULT 0,
    valid_until        TIMESTAMPTZ,
    active             BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE vendor_subscriptions (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id          UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    plan_code          VARCHAR(40) NOT NULL REFERENCES subscription_plans (code),
    billing_cycle      VARCHAR(16) NOT NULL CHECK (billing_cycle IN ('MONTHLY', 'ANNUAL')),
    status             VARCHAR(24) NOT NULL CHECK (status IN ('ACTIVE', 'GRACE_PERIOD', 'CANCELLED', 'EXPIRED')),
    amount_paid_paise  BIGINT NOT NULL DEFAULT 0,
    coupon_code        VARCHAR(40) REFERENCES subscription_coupons (code),
    current_period_start TIMESTAMPTZ NOT NULL,
    current_period_end   TIMESTAMPTZ,
    sandbox_mode       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vendor_subs_vendor ON vendor_subscriptions (vendor_id, status);

CREATE TABLE ad_campaigns (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    vendor_id           UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    title               VARCHAR(160) NOT NULL,
    package_code        VARCHAR(32) NOT NULL CHECK (package_code IN ('DAILY_BOOST', 'WEEKLY_BOOST', 'MONTHLY_BOOST')),
    target_city         VARCHAR(100),
    target_category_id  UUID REFERENCES categories (id),
    budget_paise        BIGINT NOT NULL CHECK (budget_paise > 0),
    spent_paise         BIGINT NOT NULL DEFAULT 0 CHECK (spent_paise >= 0),
    impressions         BIGINT NOT NULL DEFAULT 0,
    clicks              BIGINT NOT NULL DEFAULT 0,
    enquiries           BIGINT NOT NULL DEFAULT 0,
    start_at            TIMESTAMPTZ NOT NULL,
    end_at              TIMESTAMPTZ NOT NULL,
    status              VARCHAR(24) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAUSED', 'COMPLETED', 'CANCELLED')),
    sandbox_mode        BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (end_at > start_at)
);

CREATE INDEX idx_ad_campaigns_active ON ad_campaigns (status, target_city, target_category_id)
    WHERE status = 'ACTIVE';

CREATE TABLE ad_events (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    campaign_id UUID NOT NULL REFERENCES ad_campaigns (id) ON DELETE CASCADE,
    event_type  VARCHAR(20) NOT NULL CHECK (event_type IN ('IMPRESSION', 'CLICK', 'ENQUIRY')),
    user_id     UUID REFERENCES users (id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Verified booking reviews only (booking_id unique guarantees one verified review per booking)
CREATE TABLE reviews (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id         UUID NOT NULL UNIQUE REFERENCES bookings (id),
    vendor_id          UUID NOT NULL REFERENCES vendors (id),
    customer_user_id   UUID NOT NULL REFERENCES users (id),
    rating             INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    punctuality_rating INT CHECK (punctuality_rating BETWEEN 1 AND 5),
    quality_rating     INT CHECK (quality_rating BETWEEN 1 AND 5),
    value_rating       INT CHECK (value_rating BETWEEN 1 AND 5),
    title              VARCHAR(180),
    comment            TEXT NOT NULL,
    vendor_reply       TEXT,
    moderation_status  VARCHAR(24) NOT NULL DEFAULT 'PUBLISHED'
                       CHECK (moderation_status IN ('PUBLISHED', 'FLAGGED', 'HIDDEN')),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_reviews_vendor ON reviews (vendor_id, created_at DESC) WHERE moderation_status = 'PUBLISHED';

CREATE TABLE disputes (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id         UUID NOT NULL REFERENCES bookings (id),
    vendor_id          UUID NOT NULL REFERENCES vendors (id),
    raised_by_user_id  UUID NOT NULL REFERENCES users (id),
    category           VARCHAR(40) NOT NULL CHECK (category IN ('SERVICE_QUALITY', 'NO_SHOW', 'PRICING', 'REFUND', 'CANCELLATION', 'OTHER')),
    subject            VARCHAR(200) NOT NULL,
    description        TEXT NOT NULL,
    status             VARCHAR(24) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'UNDER_REVIEW', 'RESOLVED', 'CLOSED')),
    resolution_notes   TEXT,
    resolved_by        UUID REFERENCES users (id),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notification_logs (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    recipient_id  UUID REFERENCES users (id),
    channel       VARCHAR(20) NOT NULL CHECK (channel IN ('EMAIL', 'SMS', 'WHATSAPP', 'IN_APP')),
    destination   VARCHAR(255),
    template_code VARCHAR(80) NOT NULL,
    subject       VARCHAR(255),
    body_preview  VARCHAR(600),
    status        VARCHAR(20) NOT NULL DEFAULT 'SANDBOX_LOGGED',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
