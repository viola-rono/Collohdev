-- DevHub Posts, Centralized Media Registry, Multi-Method Fingerprints, Variants, Audio Reuse, Captions & Forced RLS

CREATE TABLE IF NOT EXISTS media_assets (
    asset_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id          UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    asset_kind             TEXT NOT NULL CHECK (asset_kind IN ('image', 'video', 'audio', 'subtitle', 'thumbnail')),
    generated_filename     TEXT NOT NULL,
    original_filename_cipher BYTEA,
    detected_mime          TEXT NOT NULL,
    original_ext           TEXT NOT NULL,
    byte_size              BIGINT NOT NULL CHECK (byte_size >= 0),
    original_format        TEXT NOT NULL,
    processed_format       TEXT NOT NULL,
    sha256_hex             TEXT NOT NULL,
    perceptual_dhash       TEXT,
    perceptual_phash       TEXT,
    audio_fingerprint      TEXT,
    video_sequence_sha256  TEXT,
    width                  INTEGER NOT NULL DEFAULT 0,
    height                 INTEGER NOT NULL DEFAULT 0,
    duration_ms            BIGINT NOT NULL DEFAULT 0,
    fps                    NUMERIC(6,2) NOT NULL DEFAULT 0,
    bitrate_bps            BIGINT NOT NULL DEFAULT 0,
    codec                  TEXT,
    processing_status      TEXT NOT NULL DEFAULT 'queued' CHECK (processing_status IN ('queued', 'processing', 'ready', 'failed')),
    reused_from_asset_id   UUID REFERENCES media_assets(asset_id) ON DELETE SET NULL,
    storage_location       TEXT NOT NULL,
    ref_count              INTEGER NOT NULL DEFAULT 1 CHECK (ref_count >= 0),
    metadata_json          JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_media_assets_sha256 ON media_assets (sha256_hex);
CREATE INDEX IF NOT EXISTS idx_media_assets_dhash ON media_assets (perceptual_dhash) WHERE perceptual_dhash IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_media_assets_audio_fp ON media_assets (audio_fingerprint) WHERE audio_fingerprint IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_media_assets_video_seq ON media_assets (video_sequence_sha256) WHERE video_sequence_sha256 IS NOT NULL;

CREATE TABLE IF NOT EXISTS media_video_variants (
    variant_id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asset_id               UUID NOT NULL REFERENCES media_assets(asset_id) ON DELETE CASCADE,
    quality_label          TEXT NOT NULL CHECK (quality_label IN ('240p', '360p', '480p', '720p', '1080p', '1440p', '2160p')),
    width                  INTEGER NOT NULL,
    height                 INTEGER NOT NULL,
    bitrate_bps            BIGINT NOT NULL,
    codec                  TEXT NOT NULL,
    byte_size              BIGINT NOT NULL,
    storage_filename       TEXT NOT NULL,
    sha256_hex             TEXT NOT NULL,
    hls_playlist_filename  TEXT,
    dash_mpd_filename      TEXT,
    verified               BOOLEAN NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (asset_id, quality_label)
);

CREATE TABLE IF NOT EXISTS media_video_frames (
    frame_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asset_id               UUID NOT NULL REFERENCES media_assets(asset_id) ON DELETE CASCADE,
    frame_index            INTEGER NOT NULL,
    pts_ms                 BIGINT NOT NULL,
    dhash_hex              TEXT NOT NULL,
    phash_hex              TEXT NOT NULL,
    storage_filename       TEXT,
    is_thumbnail_candidate BOOLEAN NOT NULL DEFAULT FALSE,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (asset_id, frame_index)
);

CREATE INDEX IF NOT EXISTS idx_media_video_frames_hashes ON media_video_frames (dhash_hex, phash_hex);

CREATE TABLE IF NOT EXISTS media_audio_tracks (
    audio_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    parent_video_asset_id  UUID REFERENCES media_assets(asset_id) ON DELETE SET NULL,
    source_audio_asset_id  UUID REFERENCES media_assets(asset_id) ON DELETE SET NULL,
    sha256_hex             TEXT NOT NULL,
    audio_fingerprint      TEXT NOT NULL,
    duration_ms            BIGINT NOT NULL DEFAULT 0,
    codec                  TEXT NOT NULL,
    sample_rate            INTEGER NOT NULL DEFAULT 48000,
    channels               SMALLINT NOT NULL DEFAULT 2,
    byte_size              BIGINT NOT NULL DEFAULT 0,
    storage_filename       TEXT NOT NULL,
    ref_count              INTEGER NOT NULL DEFAULT 1 CHECK (ref_count >= 0),
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_media_audio_tracks_fp ON media_audio_tracks (audio_fingerprint);

CREATE TABLE IF NOT EXISTS media_captions (
    caption_id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    video_asset_id         UUID REFERENCES media_assets(asset_id) ON DELETE CASCADE,
    audio_asset_id         UUID REFERENCES media_audio_tracks(audio_id) ON DELETE SET NULL,
    language_code          TEXT NOT NULL DEFAULT 'en',
    source_type            TEXT NOT NULL CHECK (source_type IN ('embedded', 'stt_generated', 'reused_audio_match', 'visual_description', 'uploaded')),
    format                 TEXT NOT NULL CHECK (format IN ('vtt', 'srt', 'txt')),
    storage_filename       TEXT NOT NULL,
    transcript_cipher      BYTEA,
    cues_json              JSONB NOT NULL DEFAULT '[]'::jsonb,
    reused_from_caption_id UUID REFERENCES media_captions(caption_id) ON DELETE SET NULL,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS media_asset_relationships (
    parent_asset_id        UUID NOT NULL REFERENCES media_assets(asset_id) ON DELETE CASCADE,
    child_asset_id         UUID NOT NULL REFERENCES media_assets(asset_id) ON DELETE CASCADE,
    relation_type          TEXT NOT NULL CHECK (relation_type IN ('derived_variant', 'extracted_audio', 'reused_audio', 'thumbnail_of', 'recombined_output', 'duplicate_match')),
    similarity_score       NUMERIC(5,4) NOT NULL DEFAULT 1.0000,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (parent_asset_id, child_asset_id, relation_type)
);

CREATE TABLE IF NOT EXISTS media_processing_jobs (
    job_id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    asset_id               UUID NOT NULL REFERENCES media_assets(asset_id) ON DELETE CASCADE,
    idempotency_key        TEXT NOT NULL UNIQUE,
    status                 TEXT NOT NULL DEFAULT 'queued' CHECK (status IN ('queued', 'running', 'completed', 'failed')),
    attempt_count          INTEGER NOT NULL DEFAULT 0,
    max_attempts           INTEGER NOT NULL DEFAULT 4,
    last_error             TEXT,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS posts (
    post_id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    author_user_id         UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    body_cipher            BYTEA,
    formatting_json        JSONB NOT NULL DEFAULT '[]'::jsonb,
    background_id          TEXT NOT NULL DEFAULT '',
    font_id                TEXT NOT NULL DEFAULT 'jakarta',
    font_size_sp           SMALLINT NOT NULL DEFAULT 18 CHECK (font_size_sp BETWEEN 14 AND 28),
    audience               TEXT NOT NULL DEFAULT 'public' CHECK (audience IN ('public', 'friends', 'subscribers', 'nobody')),
    media_count            SMALLINT NOT NULL DEFAULT 0,
    processing_status      TEXT NOT NULL DEFAULT 'ready' CHECK (processing_status IN ('processing', 'ready', 'failed')),
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_posts_author_created ON posts (author_user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS post_attachments (
    attachment_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    post_id                UUID NOT NULL REFERENCES posts(post_id) ON DELETE CASCADE,
    slot_index             SMALLINT NOT NULL CHECK (slot_index >= 0 AND slot_index < 20),
    asset_id               UUID NOT NULL REFERENCES media_assets(asset_id) ON DELETE RESTRICT,
    caption_cipher         BYTEA,
    trim_start_ms          BIGINT,
    trim_end_ms            BIGINT,
    custom_thumbnail_asset_id UUID REFERENCES media_assets(asset_id) ON DELETE SET NULL,
    UNIQUE (post_id, slot_index)
);

-- Prevent accidental deletion of shared media assets still referenced by posts or relationships
CREATE OR REPLACE FUNCTION prevent_shared_asset_delete() RETURNS TRIGGER AS $$
BEGIN
    IF OLD.ref_count > 0 THEN
        RAISE EXCEPTION 'Cannot delete media_asset % with active ref_count %', OLD.asset_id, OLD.ref_count;
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_prevent_shared_asset_delete ON media_assets;
CREATE TRIGGER trg_prevent_shared_asset_delete
    BEFORE DELETE ON media_assets
    FOR EACH ROW EXECUTE FUNCTION prevent_shared_asset_delete();

-- Forced RLS across all post and media tables
ALTER TABLE media_assets ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_assets FORCE ROW LEVEL SECURITY;
ALTER TABLE media_video_variants ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_video_variants FORCE ROW LEVEL SECURITY;
ALTER TABLE media_video_frames ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_video_frames FORCE ROW LEVEL SECURITY;
ALTER TABLE media_audio_tracks ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_audio_tracks FORCE ROW LEVEL SECURITY;
ALTER TABLE media_captions ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_captions FORCE ROW LEVEL SECURITY;
ALTER TABLE media_asset_relationships ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_asset_relationships FORCE ROW LEVEL SECURITY;
ALTER TABLE media_processing_jobs ENABLE ROW LEVEL SECURITY;
ALTER TABLE media_processing_jobs FORCE ROW LEVEL SECURITY;
ALTER TABLE posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE posts FORCE ROW LEVEL SECURITY;
ALTER TABLE post_attachments ENABLE ROW LEVEL SECURITY;
ALTER TABLE post_attachments FORCE ROW LEVEL SECURITY;

CREATE POLICY media_assets_owner_or_gateway ON media_assets
    USING (current_setting('app.current_role', true) = 'auth_gateway' OR owner_user_id::text = current_setting('app.current_user_id', true) OR current_setting('app.current_role', true) = 'admin')
    WITH CHECK (current_setting('app.current_role', true) = 'auth_gateway' OR owner_user_id::text = current_setting('app.current_user_id', true));

CREATE POLICY media_variants_gateway ON media_video_variants
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));

CREATE POLICY media_frames_gateway ON media_video_frames
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));

CREATE POLICY media_audio_gateway ON media_audio_tracks
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));

CREATE POLICY media_captions_gateway ON media_captions
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));

CREATE POLICY media_rel_gateway ON media_asset_relationships
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));

CREATE POLICY media_jobs_gateway ON media_processing_jobs
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));

CREATE POLICY posts_author_or_gateway ON posts
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin') OR author_user_id::text = current_setting('app.current_user_id', true))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin') OR author_user_id::text = current_setting('app.current_user_id', true));

CREATE POLICY post_attachments_gateway ON post_attachments
    USING (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'))
    WITH CHECK (current_setting('app.current_role', true) IN ('auth_gateway', 'admin'));
