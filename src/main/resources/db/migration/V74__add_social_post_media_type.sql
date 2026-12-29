-- V74__add_social_post_media_type.sql
-- Suporte a postagens em vídeo (MP4, MOV, WEBM) no módulo Redes Sociais

ALTER TABLE social_posts
    ADD COLUMN IF NOT EXISTS media_type VARCHAR(20) NOT NULL DEFAULT 'IMAGE';
