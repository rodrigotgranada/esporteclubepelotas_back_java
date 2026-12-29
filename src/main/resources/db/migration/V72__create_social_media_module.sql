-- V72__create_social_media_module.sql
-- Módulo Redes Sociais (Submódulos por plataforma + Histórico de Postagens / Pré-visualizações)

CREATE TABLE IF NOT EXISTS social_channels (
    id VARCHAR(36) PRIMARY KEY,
    platform VARCHAR(30) NOT NULL UNIQUE,
    display_name VARCHAR(80) NOT NULL,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    publish_mode VARCHAR(30) NOT NULL DEFAULT 'PREVIEW',
    account_handle VARCHAR(120),
    external_account_id VARCHAR(120),
    encrypted_access_token TEXT,
    encrypted_refresh_token TEXT,
    token_expires_at TIMESTAMP WITH TIME ZONE,
    bio_link_cta VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

INSERT INTO social_channels (id, platform, display_name, is_enabled, publish_mode, account_handle, bio_link_cta)
VALUES
    ('sc-facebook-001', 'FACEBOOK', 'Facebook Oficial', true, 'PREVIEW', 'Esporte Clube Pelotas', 'Confira todos os detalhes no portal oficial:'),
    ('sc-instagram-001', 'INSTAGRAM', 'Instagram (@ecpelotas)', true, 'PREVIEW', '@ecpelotas', 'Leia a matéria completa no link da bio / ecpelotas.com.br'),
    ('sc-tiktok-001', 'TIKTOK', 'TikTok Oficial', true, 'PREVIEW', '@ecpelotas', 'Veja a cobertura completa em ecpelotas.com.br')
ON CONFLICT (platform) DO NOTHING;

CREATE TABLE IF NOT EXISTS social_posts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    news_article_id VARCHAR(36),
    news_title VARCHAR(255),
    article_url TEXT NOT NULL,
    image_url TEXT NOT NULL,
    caption TEXT NOT NULL,
    created_by_user_id VARCHAR(36),
    created_by_name VARCHAR(120),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_social_posts_created_at ON social_posts(created_at DESC);

CREATE TABLE IF NOT EXISTS social_post_targets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    social_post_id UUID NOT NULL REFERENCES social_posts(id) ON DELETE CASCADE,
    platform VARCHAR(30) NOT NULL,
    channel_enabled_snapshot BOOLEAN NOT NULL DEFAULT TRUE,
    custom_caption TEXT NOT NULL,
    target_status VARCHAR(30) NOT NULL DEFAULT 'SIMULATED',
    external_post_id VARCHAR(160),
    external_post_url TEXT,
    error_message TEXT,
    published_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_social_post_targets_post_id ON social_post_targets(social_post_id);

INSERT INTO public.system_modules (id, name, slug, description, is_active, created_at, updated_at)
VALUES (
    'm-social-001',
    'Redes Sociais',
    'social_media',
    'Publicação cruzada e pré-visualização de matérias para Facebook, Instagram e TikTok oficiais do clube',
    true,
    NOW(),
    NOW()
) ON CONFLICT (slug) DO UPDATE
SET name = EXCLUDED.name,
    description = EXCLUDED.description,
    updated_at = NOW();

INSERT INTO permission_group_permissions (group_id, permission)
VALUES
    ('pg-comunicacao-001', 'social_media.read'),
    ('pg-comunicacao-001', 'social_media.create'),
    ('pg-comunicacao-001', 'social_media.update'),
    ('pg-comunicacao-001', 'social_media.delete')
ON CONFLICT DO NOTHING;
