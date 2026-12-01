-- V57__add_ai_provider_to_settings.sql

ALTER TABLE settings
    ADD COLUMN IF NOT EXISTS ai_provider VARCHAR(20);
