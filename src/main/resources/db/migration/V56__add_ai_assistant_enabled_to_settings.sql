-- V56__add_ai_assistant_enabled_to_settings.sql

ALTER TABLE settings
    ADD COLUMN IF NOT EXISTS ai_assistant_enabled BOOLEAN NOT NULL DEFAULT TRUE;
