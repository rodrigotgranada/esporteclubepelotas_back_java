-- V61: Tabela de promoções do portal (banner modal central na entrada) e módulo RBAC
CREATE TABLE IF NOT EXISTS promotions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(160) NOT NULL,
    image_url TEXT NOT NULL,
    target_url TEXT,
    button_label VARCHAR(80),
    is_active BOOLEAN NOT NULL DEFAULT FALSE,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_by_id VARCHAR(36) REFERENCES users(id) ON DELETE SET NULL,
    updated_by_id VARCHAR(36) REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_promotions_active_lookup
    ON promotions (is_active, is_deleted, updated_at DESC);

INSERT INTO system_modules (id, name, slug, description, is_active, created_at, updated_at)
VALUES (
    'm-promotions-001',
    'Promoções & Popups',
    'promotions',
    'Campanhas promocionais e banner modal na abertura do portal',
    TRUE,
    NOW(),
    NOW()
)
ON CONFLICT (slug) DO NOTHING;
