-- V73__add_social_channel_app_credentials.sql
-- Credenciais dinâmicas por rede social (Meta App ID/Secret + TikTok Client Key/Secret + modo LIVE/PREVIEW)

ALTER TABLE social_channels
    ADD COLUMN IF NOT EXISTS app_id VARCHAR(160),
    ADD COLUMN IF NOT EXISTS encrypted_app_secret TEXT,
    ADD COLUMN IF NOT EXISTS api_version VARCHAR(30),
    ADD COLUMN IF NOT EXISTS redirect_uri VARCHAR(500),
    ADD COLUMN IF NOT EXISTS default_privacy_level VARCHAR(40),
    ADD COLUMN IF NOT EXISTS last_validated_at TIMESTAMP WITH TIME ZONE;

UPDATE social_channels
SET api_version = COALESCE(api_version, 'v21.0')
WHERE platform IN ('FACEBOOK', 'INSTAGRAM');

UPDATE social_channels
SET api_version = COALESCE(api_version, 'v2'),
    default_privacy_level = COALESCE(default_privacy_level, 'SELF_ONLY')
WHERE platform = 'TIKTOK';
