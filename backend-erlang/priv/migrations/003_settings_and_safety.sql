-- DevHub Settings, Privacy & Security Controls, Blocked Accounts, Safety Tickets, Audit Logs & Forced RLS

CREATE TABLE IF NOT EXISTS user_settings (
    user_id                  UUID PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    push_notifications       BOOLEAN NOT NULL DEFAULT TRUE,
    email_notifications      BOOLEAN NOT NULL DEFAULT TRUE,
    sms_notifications        BOOLEAN NOT NULL DEFAULT FALSE,

    who_view_profile         TEXT NOT NULL DEFAULT 'anyone'
                             CHECK (who_view_profile IN ('anyone', 'friends', 'nobody')),
    who_message_request      TEXT NOT NULL DEFAULT 'anyone'
                             CHECK (who_message_request IN ('anyone', 'friends', 'nobody')),
    who_copy_messages        TEXT NOT NULL DEFAULT 'friends'
                             CHECK (who_copy_messages IN ('anyone', 'friends', 'nobody')),
    who_download_media       TEXT NOT NULL DEFAULT 'friends'
                             CHECK (who_download_media IN ('anyone', 'friends', 'nobody')),
    who_forward_messages     TEXT NOT NULL DEFAULT 'friends'
                             CHECK (who_forward_messages IN ('anyone', 'friends', 'nobody')),
    who_screenshot_chats     TEXT NOT NULL DEFAULT 'anyone'
                             CHECK (who_screenshot_chats IN ('anyone', 'nobody')),
    who_see_followers        TEXT NOT NULL DEFAULT 'anyone'
                             CHECK (who_see_followers IN ('anyone', 'friends', 'nobody')),
    who_see_subscribers      TEXT NOT NULL DEFAULT 'anyone'
                             CHECK (who_see_subscribers IN ('anyone', 'friends', 'nobody')),
    who_last_seen            TEXT NOT NULL DEFAULT 'friends'
                             CHECK (who_last_seen IN ('anyone', 'friends', 'nobody')),

    online_indicators        BOOLEAN NOT NULL DEFAULT TRUE,
    typing_indicators        BOOLEAN NOT NULL DEFAULT TRUE,
    read_receipts            BOOLEAN NOT NULL DEFAULT TRUE,
    delivery_status          BOOLEAN NOT NULL DEFAULT TRUE,

    appearance_mode          TEXT NOT NULL DEFAULT 'auto'
                             CHECK (appearance_mode IN ('auto', 'light', 'dark')),
    auto_play_media          BOOLEAN NOT NULL DEFAULT TRUE,
    download_network         TEXT NOT NULL DEFAULT 'wifi_only'
                             CHECK (download_network IN ('wifi_only', 'wifi_and_cellular', 'ask')),
    download_quality         TEXT NOT NULL DEFAULT 'high'
                             CHECK (download_quality IN ('original', 'high', 'standard', 'data_saver')),
    download_max_mb          INTEGER NOT NULL DEFAULT 25
                             CHECK (download_max_mb BETWEEN 5 AND 250),
    auto_download_photos     BOOLEAN NOT NULL DEFAULT TRUE,
    auto_download_videos     BOOLEAN NOT NULL DEFAULT FALSE,
    qr_color_hex             CHAR(7) NOT NULL DEFAULT '#D11922'
                             CHECK (qr_color_hex ~ '^#[0-9A-Fa-f]{6}$'),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS blocked_accounts (
    blocker_user_id          UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    blocked_user_id          UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    blocked_username         TEXT NOT NULL,
    blocked_display_name     TEXT NOT NULL,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (blocker_user_id, blocked_user_id),
    CHECK (blocker_user_id <> blocked_user_id)
);

CREATE TABLE IF NOT EXISTS safety_tickets (
    ticket_id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                  UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    category                 TEXT NOT NULL
                             CHECK (category IN ('account_security', 'harassment', 'privacy', 'technical', 'other')),
    subject_cipher           BYTEA NOT NULL,
    description_cipher       BYTEA NOT NULL,
    status                   TEXT NOT NULL DEFAULT 'open'
                             CHECK (status IN ('open', 'in_review', 'resolved')),
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS settings_audit_logs (
    event_id                 BIGSERIAL PRIMARY KEY,
    user_id                  UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    device_id_hash           TEXT NOT NULL,
    ip_hmac                  TEXT NOT NULL,
    action                   TEXT NOT NULL,
    outcome                  TEXT NOT NULL,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Enable and FORCE Row-Level Security on all tables
ALTER TABLE user_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_settings FORCE ROW LEVEL SECURITY;

ALTER TABLE blocked_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE blocked_accounts FORCE ROW LEVEL SECURITY;

ALTER TABLE safety_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE safety_tickets FORCE ROW LEVEL SECURITY;

ALTER TABLE settings_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE settings_audit_logs FORCE ROW LEVEL SECURITY;

CREATE POLICY user_settings_owner_or_gateway ON user_settings
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY blocked_accounts_owner_or_gateway ON blocked_accounts
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR blocker_user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR blocker_user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY safety_tickets_owner_or_gateway ON safety_tickets
    USING (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
        OR current_setting('app.current_role', true) = 'admin'
    )
    WITH CHECK (
        current_setting('app.current_role', true) = 'auth_gateway'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY settings_audit_logs_read ON settings_audit_logs
    FOR SELECT
    USING (
        current_setting('app.current_role', true) = 'admin'
        OR user_id::text = current_setting('app.current_user_id', true)
    );

CREATE POLICY settings_audit_logs_insert ON settings_audit_logs
    FOR INSERT
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway');
