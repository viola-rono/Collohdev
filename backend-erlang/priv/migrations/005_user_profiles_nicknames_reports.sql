-- DevHub Public Profiles, Subscriptions, Private Nicknames, User Reports & Forced RLS

ALTER TABLE user_profiles
    ADD COLUMN IF NOT EXISTS subscribers_count INTEGER NOT NULL DEFAULT 0 CHECK (subscribers_count >= 0);

CREATE TABLE IF NOT EXISTS user_subscriptions (
    subscriber_id      UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    creator_id         UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (subscriber_id, creator_id),
    CHECK (subscriber_id <> creator_id)
);

CREATE INDEX IF NOT EXISTS idx_user_subscriptions_creator
    ON user_subscriptions (creator_id, created_at DESC);

CREATE TABLE IF NOT EXISTS user_nicknames (
    viewer_user_id     UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    target_user_id     UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    nickname_cipher    BYTEA NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (viewer_user_id, target_user_id),
    CHECK (viewer_user_id <> target_user_id)
);

CREATE TABLE IF NOT EXISTS user_reports (
    report_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_user_id   UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    target_user_id     UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    reason_category    TEXT NOT NULL CHECK (reason_category IN ('spam', 'harassment', 'impersonation', 'inappropriate', 'scam', 'other')),
    details_cipher     BYTEA NOT NULL,
    status             TEXT NOT NULL DEFAULT 'submitted' CHECK (status IN ('submitted', 'in_review', 'resolved')),
    device_id_hash     TEXT NOT NULL,
    ip_hmac            TEXT NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (reporter_user_id <> target_user_id)
);

CREATE INDEX IF NOT EXISTS idx_user_reports_reporter_time
    ON user_reports (reporter_user_id, created_at DESC);

ALTER TABLE user_subscriptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_subscriptions FORCE ROW LEVEL SECURITY;

ALTER TABLE user_nicknames ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_nicknames FORCE ROW LEVEL SECURITY;

ALTER TABLE user_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_reports FORCE ROW LEVEL SECURITY;

CREATE POLICY user_subscriptions_owner_or_gateway ON user_subscriptions
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR subscriber_id::text = current_setting('app.current_user_id', true)
        OR creator_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR subscriber_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY user_nicknames_viewer_or_gateway ON user_nicknames
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR viewer_user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR viewer_user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY user_reports_reporter_or_gateway ON user_reports
    FOR SELECT
    USING (
        current_setting('app.current_role', true) = 'admin'
        OR current_setting('app.current_role', true) = 'auth_gateway'
        OR reporter_user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY user_reports_insert_gateway ON user_reports
    FOR INSERT
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');
