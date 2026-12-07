-- DevHub PostgreSQL Schema with Encryption-at-Rest Columns, Device-Bound Sessions,
-- Rate Limiting (60s -> 1h per device/IP/phone), Persistent Audit Logging, and Strict RLS.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Dedicated runtime roles (provisioned without superuser privileges)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'devhub_member') THEN
        CREATE ROLE devhub_member NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'devhub_auth_gateway') THEN
        CREATE ROLE devhub_auth_gateway NOLOGIN;
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS users (
    user_id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    role               TEXT NOT NULL DEFAULT 'member'
                       CHECK (role IN ('member', 'moderator', 'admin')),
    phone_hmac         TEXT UNIQUE,
    phone_ciphertext   BYTEA,
    google_sub_hmac    TEXT UNIQUE,
    email_ciphertext   BYTEA,
    is_active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS user_devices (
    device_id_hash     TEXT PRIMARY KEY,
    user_id            UUID REFERENCES users(user_id) ON DELETE SET NULL,
    platform           TEXT NOT NULL CHECK (platform IN ('android', 'ios', 'ipados', 'watchos')),
    first_seen_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    is_blocked         BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS otp_challenges (
    challenge_id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_hmac         TEXT NOT NULL,
    device_id_hash     TEXT NOT NULL,
    ip_hmac            TEXT NOT NULL,
    otp_hash           TEXT NOT NULL,
    attempts_remaining SMALLINT NOT NULL DEFAULT 5 CHECK (attempts_remaining >= 0),
    expires_at         TIMESTAMPTZ NOT NULL,
    consumed_at        TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_otp_challenges_lookup
    ON otp_challenges (phone_hmac, device_id_hash, created_at DESC)
    WHERE consumed_at IS NULL;

CREATE TABLE IF NOT EXISTS rate_limit_buckets (
    scope_type         TEXT NOT NULL CHECK (scope_type IN ('device', 'ip', 'phone')),
    scope_key_hmac     TEXT NOT NULL,
    send_count         INTEGER NOT NULL DEFAULT 0,
    resend_unlock_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    hour_cooldown_until TIMESTAMPTZ,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (scope_type, scope_key_hmac)
);

CREATE TABLE IF NOT EXISTS sessions (
    session_id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    device_id_hash          TEXT NOT NULL REFERENCES user_devices(device_id_hash) ON DELETE CASCADE,
    access_jti              UUID NOT NULL UNIQUE,
    refresh_token_hash      TEXT NOT NULL UNIQUE,
    role_snapshot           TEXT NOT NULL CHECK (role_snapshot IN ('member', 'moderator', 'admin')),
    issued_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at              TIMESTAMPTZ NOT NULL,
    revoked_at              TIMESTAMPTZ,
    rotated_from_session_id UUID REFERENCES sessions(session_id)
);

CREATE INDEX IF NOT EXISTS idx_sessions_active_user_device
    ON sessions (user_id, device_id_hash)
    WHERE revoked_at IS NULL;

CREATE TABLE IF NOT EXISTS revoked_tokens (
    jti                UUID PRIMARY KEY,
    user_id            UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    device_id_hash     TEXT NOT NULL,
    revoked_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reason             TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS auth_audit_logs (
    event_id           BIGSERIAL PRIMARY KEY,
    user_id            UUID,
    device_id_hash     TEXT NOT NULL,
    ip_hmac            TEXT NOT NULL,
    endpoint           TEXT NOT NULL,
    action             TEXT NOT NULL,
    outcome            TEXT NOT NULL,
    role               TEXT NOT NULL DEFAULT 'anonymous',
    metadata_cipher    BYTEA,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_auth_audit_logs_user_time
    ON auth_audit_logs (user_id, created_at DESC);

-- Enable and FORCE Row-Level Security across all tables
ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE users FORCE ROW LEVEL SECURITY;

ALTER TABLE user_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_devices FORCE ROW LEVEL SECURITY;

ALTER TABLE otp_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE otp_challenges FORCE ROW LEVEL SECURITY;

ALTER TABLE rate_limit_buckets ENABLE ROW LEVEL SECURITY;
ALTER TABLE rate_limit_buckets FORCE ROW LEVEL SECURITY;

ALTER TABLE sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE sessions FORCE ROW LEVEL SECURITY;

ALTER TABLE revoked_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE revoked_tokens FORCE ROW LEVEL SECURITY;

ALTER TABLE auth_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE auth_audit_logs FORCE ROW LEVEL SECURITY;

-- RLS Policies: User & Device Isolation + Auth Gateway Scoped Access
CREATE POLICY users_self_or_gateway ON users
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY devices_owner_or_gateway ON user_devices
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR device_id_hash = current_setting('app.current_device_id', true)
        OR user_id::text = current_setting('app.current_user_id', true)
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR device_id_hash = current_setting('app.current_device_id', true)
    );

CREATE POLICY otp_gateway_only ON otp_challenges
    USING (current_setting('app.current_role', true) = 'auth_gateway')
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');

CREATE POLICY rate_limits_gateway_only ON rate_limit_buckets
    USING (current_setting('app.current_role', true) = 'auth_gateway')
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');

CREATE POLICY sessions_device_bound ON sessions
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR (
            user_id::text = current_setting('app.current_user_id', true)
            AND device_id_hash = current_setting('app.current_device_id', true)
            AND revoked_at IS NULL
        )
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR (
            user_id::text = current_setting('app.current_user_id', true)
            AND device_id_hash = current_setting('app.current_device_id', true)
        )
    );

CREATE POLICY revoked_tokens_gateway_or_self ON revoked_tokens
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
    )
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');

-- Audit log is append-only: read restricted to admin or self, insert restricted to auth_gateway
CREATE POLICY audit_logs_read_policy ON auth_audit_logs
    FOR SELECT
    USING (
        current_setting('app.current_role', true) = 'admin'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY audit_logs_insert_policy ON auth_audit_logs
    FOR INSERT
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');
