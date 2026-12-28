-- V1: Extensions, IAM, Platform Configuration, Feature Flags, Audit Logs

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Users table (single authoritative identity table; supports local Argon2id & external OIDC subject mapping)
CREATE TABLE users (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email                 VARCHAR(255) NOT NULL,
    phone                 VARCHAR(32),
    full_name             VARCHAR(160) NOT NULL,
    password_hash         TEXT,
    external_subject      VARCHAR(255),
    preferred_locale      VARCHAR(16) NOT NULL DEFAULT 'en-IN',
    status                VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'
                          CHECK (status IN ('ACTIVE', 'LOCKED', 'SUSPENDED', 'PENDING_VERIFICATION', 'DELETED')),
    email_verified        BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_enabled           BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_secret_encrypted  TEXT,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until          TIMESTAMPTZ,
    last_login_at         TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version               BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));
CREATE UNIQUE INDEX uq_users_external_subject ON users (external_subject) WHERE external_subject IS NOT NULL;

CREATE TABLE user_roles (
    user_id    UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role       VARCHAR(40) NOT NULL
               CHECK (role IN ('ROLE_CUSTOMER', 'ROLE_VENDOR', 'ROLE_PLANNER', 'ROLE_ADMIN', 'ROLE_FINANCE_ADMIN')),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, role)
);

-- Persisted refresh token sessions (token stored as SHA-256 hex digest, rotated on every use)
CREATE TABLE refresh_sessions (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id            UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash         VARCHAR(64) NOT NULL UNIQUE,
    user_agent         VARCHAR(512),
    ip_address         VARCHAR(64),
    expires_at         TIMESTAMPTZ NOT NULL,
    revoked_at         TIMESTAMPTZ,
    replaced_by_id     UUID,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_sessions_user ON refresh_sessions (user_id) WHERE revoked_at IS NULL;

-- Dynamic platform configuration (fees, taxes, caps, regional defaults — never hardcoded)
CREATE TABLE platform_config (
    config_key    VARCHAR(100) PRIMARY KEY,
    config_value  TEXT NOT NULL,
    value_type    VARCHAR(20) NOT NULL CHECK (value_type IN ('INTEGER', 'DECIMAL', 'STRING', 'BOOLEAN', 'JSON')),
    description   VARCHAR(500) NOT NULL,
    is_public     BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by    UUID REFERENCES users (id),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE feature_flags (
    flag_key       VARCHAR(100) PRIMARY KEY,
    enabled        BOOLEAN NOT NULL DEFAULT FALSE,
    description    VARCHAR(500) NOT NULL,
    rollout_pct    INT NOT NULL DEFAULT 100 CHECK (rollout_pct BETWEEN 0 AND 100),
    updated_by     UUID REFERENCES users (id),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Immutable audit trail for privileged & financial actions
CREATE TABLE audit_logs (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    actor_id      UUID REFERENCES users (id),
    actor_email   VARCHAR(255),
    actor_role    VARCHAR(64),
    action        VARCHAR(120) NOT NULL,
    entity_type   VARCHAR(80) NOT NULL,
    entity_id     VARCHAR(120),
    summary       VARCHAR(500),
    metadata      JSONB NOT NULL DEFAULT '{}'::jsonb,
    ip_address    VARCHAR(64),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id);
