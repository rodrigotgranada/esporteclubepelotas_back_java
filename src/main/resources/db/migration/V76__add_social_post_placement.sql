-- V76__add_social_post_placement.sql
-- Permite escolher entre publicação no Feed (padrão) ou Stories (Instagram / Facebook)

ALTER TABLE social_posts
    ADD COLUMN IF NOT EXISTS placement VARCHAR(20) NOT NULL DEFAULT 'FEED';

ALTER TABLE social_posts
    ALTER COLUMN caption DROP NOT NULL;
