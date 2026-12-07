-- DevHub Community Follows, Per-Minute Rate Limiting, Anti-Bot Risk Scoring, Audit Logs & Forced RLS

CREATE TABLE IF NOT EXISTS user_follows (
    follower_id        UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    followee_id        UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (follower_id, followee_id),
    CHECK (follower_id <> followee_id)
);

CREATE INDEX IF NOT EXISTS idx_user_follows_followee
    ON user_follows (followee_id, created_at DESC);

CREATE TABLE IF NOT EXISTS community_follow_events (
    event_id           BIGSERIAL PRIMARY KEY,
    actor_user_id      UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    target_user_id     UUID NOT NULL,
    device_id_hash     TEXT NOT NULL,
    ip_hmac            TEXT NOT NULL,
    action             TEXT NOT NULL CHECK (action IN ('follow', 'unfollow')),
    risk_score         INTEGER NOT NULL DEFAULT 0 CHECK (risk_score BETWEEN 0 AND 100),
    blocked            BOOLEAN NOT NULL DEFAULT FALSE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_comm_events_actor_time
    ON community_follow_events (actor_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_comm_events_device_time
    ON community_follow_events (device_id_hash, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_comm_events_ip_time
    ON community_follow_events (ip_hmac, created_at DESC);

CREATE TABLE IF NOT EXISTS community_rate_limits (
    actor_key          TEXT PRIMARY KEY,
    risk_score         INTEGER NOT NULL DEFAULT 0 CHECK (risk_score BETWEEN 0 AND 100),
    blocked_until      TIMESTAMPTZ,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Enable and FORCE Row-Level Security on all community tables
ALTER TABLE user_follows ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_follows FORCE ROW LEVEL SECURITY;

ALTER TABLE community_follow_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE community_follow_events FORCE ROW LEVEL SECURITY;

ALTER TABLE community_rate_limits ENABLE ROW LEVEL SECURITY;
ALTER TABLE community_rate_limits FORCE ROW LEVEL SECURITY;

CREATE POLICY user_follows_owner_or_gateway ON user_follows
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR follower_id::text = current_setting('app.current_user_id', true)
        OR followee_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR follower_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY community_follow_events_read ON community_follow_events
    FOR SELECT
    USING (
        current_setting('app.current_role', true) = 'admin'
        OR current_setting('app.current_role', true) = 'auth_gateway'
        OR actor_user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY community_follow_events_insert ON community_follow_events
    FOR INSERT
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');

CREATE POLICY community_rate_limits_gateway_only ON community_rate_limits
    USING (
        current_setting('app.current_role', true) IN ('auth_gateway', 'admin')
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
    );
