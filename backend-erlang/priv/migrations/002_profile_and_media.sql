-- DevHub Owner Profile, Encrypted PII Columns, Sanitized Media Fingerprints, Audit Logging & Strict RLS

CREATE TABLE IF NOT EXISTS user_profiles (
    user_id            UUID PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    display_name_cipher BYTEA NOT NULL,
    username           TEXT NOT NULL UNIQUE
                       CHECK (username ~ '^[a-z0-9_]{4,24}$'),
    country_iso        CHAR(2) NOT NULL DEFAULT 'NG'
                       CHECK (country_iso ~ '^[A-Z]{2}$'),
    gender             TEXT NOT NULL DEFAULT 'prefer_not_to_say'
                       CHECK (gender IN ('prefer_not_to_say', 'male', 'female', 'non_binary', 'other')),
    dob_cipher         BYTEA,
    phone_hmac         TEXT,
    phone_cipher       BYTEA,
    phone_verified     BOOLEAN NOT NULL DEFAULT FALSE,
    bio_cipher         BYTEA,
    followers_count    INTEGER NOT NULL DEFAULT 0 CHECK (followers_count >= 0),
    following_count    INTEGER NOT NULL DEFAULT 0 CHECK (following_count >= 0),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS profile_media (
    media_id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    media_kind         TEXT NOT NULL CHECK (media_kind IN ('avatar', 'background')),
    slot_index         SMALLINT NOT NULL DEFAULT 0 CHECK (slot_index BETWEEN 0 AND 4),
    storage_filename   TEXT NOT NULL UNIQUE,
    mime_type          TEXT NOT NULL CHECK (mime_type IN ('image/webp', 'image/jpeg', 'image/png')),
    byte_size          INTEGER NOT NULL CHECK (byte_size > 0 AND byte_size <= 10485760),
    fingerprint_sha256 CHAR(64) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, media_kind, slot_index)
);

CREATE INDEX IF NOT EXISTS idx_profile_media_fingerprint
    ON profile_media (fingerprint_sha256);

CREATE TABLE IF NOT EXISTS profile_audit_logs (
    event_id           BIGSERIAL PRIMARY KEY,
    user_id            UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    device_id_hash     TEXT NOT NULL,
    ip_hmac            TEXT NOT NULL,
    action             TEXT NOT NULL,
    outcome            TEXT NOT NULL,
    media_fingerprint  CHAR(64),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Enable and FORCE Row-Level Security
ALTER TABLE user_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_profiles FORCE ROW LEVEL SECURITY;

ALTER TABLE profile_media ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_media FORCE ROW LEVEL SECURITY;

ALTER TABLE profile_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE profile_audit_logs FORCE ROW LEVEL SECURITY;

CREATE POLICY user_profiles_owner_or_gateway ON user_profiles
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY profile_media_owner_or_gateway ON profile_media
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY profile_audit_logs_read ON profile_audit_logs
    FOR SELECT
    USING (
        current_setting('app.current_role', true) = 'admin'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY profile_audit_logs_insert ON profile_audit_logs
    FOR INSERT
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');
