-- V71__add_coming_soon_settings.sql
-- Modo "Em Breve" (Coming Soon) configurável exclusivamente pelo OWNER no painel Gestão.

ALTER TABLE settings
    ADD COLUMN IF NOT EXISTS coming_soon_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS coming_soon_image_url TEXT;
