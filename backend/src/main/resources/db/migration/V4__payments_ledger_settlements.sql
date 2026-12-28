-- V4: Payments, Webhook Inbox, Idempotency, Append-Only Double-Entry Ledger, Settlements & Refunds

CREATE TABLE booking_payments (
    id                        UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    payment_reference         VARCHAR(50) NOT NULL UNIQUE,
    booking_id                UUID NOT NULL REFERENCES bookings (id),
    customer_user_id          UUID NOT NULL REFERENCES users (id),
    vendor_id                 UUID NOT NULL REFERENCES vendors (id),
    payment_type              VARCHAR(24) NOT NULL CHECK (payment_type IN ('ADVANCE', 'INSTALMENT', 'MILESTONE', 'FULL')),
    provider                  VARCHAR(40) NOT NULL,
    provider_order_id         VARCHAR(120),
    provider_payment_id       VARCHAR(120),
    sandbox_mode              BOOLEAN NOT NULL DEFAULT TRUE,
    vendor_amount_paise       BIGINT NOT NULL CHECK (vendor_amount_paise >= 0),
    convenience_fee_paise     BIGINT NOT NULL DEFAULT 0 CHECK (convenience_fee_paise >= 0),
    platform_fee_ex_gst_paise BIGINT NOT NULL DEFAULT 0 CHECK (platform_fee_ex_gst_paise >= 0),
    gst_paise                 BIGINT NOT NULL DEFAULT 0 CHECK (gst_paise >= 0),
    vendor_commission_paise   BIGINT NOT NULL DEFAULT 0 CHECK (vendor_commission_paise >= 0),
    total_charged_paise       BIGINT NOT NULL CHECK (total_charged_paise > 0),
    refunded_paise            BIGINT NOT NULL DEFAULT 0 CHECK (refunded_paise >= 0),
    currency                  VARCHAR(3) NOT NULL DEFAULT 'INR',
    status                    VARCHAR(28) NOT NULL
                              CHECK (status IN ('CREATED', 'AUTHORIZED', 'CAPTURED', 'FAILED', 'EXPIRED', 'PARTIALLY_REFUNDED', 'REFUNDED')),
    idempotency_key           VARCHAR(120) UNIQUE,
    failure_reason            VARCHAR(400),
    captured_at               TIMESTAMPTZ,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_payments_booking ON booking_payments (booking_id);
CREATE INDEX idx_booking_payments_vendor ON booking_payments (vendor_id);

-- Durable webhook inbox with deduplication
CREATE TABLE payment_webhook_inbox (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    provider           VARCHAR(40) NOT NULL,
    event_id           VARCHAR(160) NOT NULL,
    event_type         VARCHAR(80) NOT NULL,
    signature_valid    BOOLEAN NOT NULL,
    payload            JSONB NOT NULL,
    processing_status  VARCHAR(24) NOT NULL DEFAULT 'RECEIVED'
                       CHECK (processing_status IN ('RECEIVED', 'PROCESSED', 'DUPLICATE', 'FAILED', 'IGNORED')),
    error_message      TEXT,
    received_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at       TIMESTAMPTZ,
    UNIQUE (provider, event_id)
);

CREATE TABLE idempotency_keys (
    idempotency_key  VARCHAR(140) PRIMARY KEY,
    scope            VARCHAR(60) NOT NULL,
    response_status  INT,
    response_body    JSONB,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at       TIMESTAMPTZ NOT NULL
);

-- Chart of accounts for double-entry ledger
CREATE TABLE ledger_accounts (
    code          VARCHAR(60) PRIMARY KEY,
    name          VARCHAR(140) NOT NULL,
    account_type  VARCHAR(24) NOT NULL CHECK (account_type IN ('ASSET', 'LIABILITY', 'REVENUE', 'EXPENSE', 'EQUITY')),
    description   VARCHAR(300)
);

-- Append-only Journal Entries
CREATE TABLE journal_entries (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    entry_reference VARCHAR(50) NOT NULL UNIQUE,
    entry_type      VARCHAR(40) NOT NULL
                    CHECK (entry_type IN (
                        'PAYMENT_CAPTURE', 'VENDOR_SETTLEMENT', 'REFUND',
                        'SUBSCRIPTION_PAYMENT', 'AD_PAYMENT', 'REVERSAL', 'ADJUSTMENT'
                    )),
    reference_type  VARCHAR(40) NOT NULL,
    reference_id    UUID NOT NULL,
    vendor_id       UUID REFERENCES vendors (id),
    description     VARCHAR(400) NOT NULL,
    reverses_id     UUID REFERENCES journal_entries (id),
    posted_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by      UUID REFERENCES users (id)
);

CREATE TABLE journal_lines (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    entry_id      UUID NOT NULL REFERENCES journal_entries (id),
    account_code  VARCHAR(60) NOT NULL REFERENCES ledger_accounts (code),
    vendor_id     UUID REFERENCES vendors (id),
    direction     VARCHAR(6) NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount_paise  BIGINT NOT NULL CHECK (amount_paise > 0),
    currency      VARCHAR(3) NOT NULL DEFAULT 'INR',
    memo          VARCHAR(240)
);

CREATE INDEX idx_journal_lines_entry ON journal_lines (entry_id);
CREATE INDEX idx_journal_lines_account_vendor ON journal_lines (account_code, vendor_id);

-- Enforce append-only immutability on financial ledger rows at the DB layer!
CREATE OR REPLACE FUNCTION prevent_ledger_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Financial ledger records are append-only and cannot be modified or deleted. Post a reversal/adjustment entry instead.';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_journal_entries_immutable
    BEFORE UPDATE OR DELETE ON journal_entries
    FOR EACH ROW EXECUTE FUNCTION prevent_ledger_mutation();

CREATE TRIGGER trg_journal_lines_immutable
    BEFORE UPDATE OR DELETE ON journal_lines
    FOR EACH ROW EXECUTE FUNCTION prevent_ledger_mutation();

-- Vendor Settlements (Razorpay Route / Cashfree Easy Split payout records)
CREATE TABLE vendor_settlements (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    settlement_reference  VARCHAR(50) NOT NULL UNIQUE,
    vendor_id             UUID NOT NULL REFERENCES vendors (id),
    booking_id            UUID REFERENCES bookings (id),
    payment_id            UUID REFERENCES booking_payments (id),
    provider              VARCHAR(40) NOT NULL,
    provider_transfer_id  VARCHAR(120),
    sandbox_mode          BOOLEAN NOT NULL DEFAULT TRUE,
    amount_paise          BIGINT NOT NULL CHECK (amount_paise > 0),
    currency              VARCHAR(3) NOT NULL DEFAULT 'INR',
    status                VARCHAR(24) NOT NULL DEFAULT 'PENDING'
                          CHECK (status IN ('PENDING', 'SCHEDULED', 'PROCESSING', 'SETTLED', 'FAILED', 'REVERSED')),
    scheduled_for         TIMESTAMPTZ,
    settled_at            TIMESTAMPTZ,
    failure_reason        VARCHAR(400),
    retry_count           INT NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vendor_settlements_vendor ON vendor_settlements (vendor_id, created_at DESC);

CREATE TABLE refunds (
    id                   UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    refund_reference     VARCHAR(50) NOT NULL UNIQUE,
    booking_id           UUID NOT NULL REFERENCES bookings (id),
    payment_id           UUID NOT NULL REFERENCES booking_payments (id),
    requested_by         UUID REFERENCES users (id),
    approved_by          UUID REFERENCES users (id),
    vendor_portion_paise BIGINT NOT NULL CHECK (vendor_portion_paise >= 0),
    fee_portion_paise    BIGINT NOT NULL DEFAULT 0 CHECK (fee_portion_paise >= 0),
    gst_portion_paise    BIGINT NOT NULL DEFAULT 0 CHECK (gst_portion_paise >= 0),
    total_refund_paise   BIGINT NOT NULL CHECK (total_refund_paise > 0),
    reason               TEXT NOT NULL,
    status               VARCHAR(24) NOT NULL DEFAULT 'REQUESTED'
                         CHECK (status IN ('REQUESTED', 'APPROVED', 'PROCESSING', 'COMPLETED', 'REJECTED', 'FAILED')),
    provider_refund_id   VARCHAR(120),
    processed_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
