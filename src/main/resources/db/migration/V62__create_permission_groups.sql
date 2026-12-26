-- V62: Grupos Pré-Cadastrados de Permissões gerenciados pelo OWNER
CREATE TABLE IF NOT EXISTS permission_groups (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(80) NOT NULL UNIQUE,
    label VARCHAR(120) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS permission_group_permissions (
    group_id VARCHAR(36) NOT NULL,
    permission VARCHAR(100) NOT NULL,
    PRIMARY KEY (group_id, permission),
    CONSTRAINT fk_permission_group_perms_group
        FOREIGN KEY (group_id) REFERENCES permission_groups(id) ON DELETE CASCADE
);

INSERT INTO permission_groups (id, name, label, description, created_at, updated_at)
VALUES
    ('pg-comunicacao-001', 'COMUNICACAO_MARKETING', 'Comunicação & Marketing', 'Pacote completo para imprensa, promoções, enquetes e newsletter', NOW(), NOW()),
    ('pg-futebol-001', 'DEPARTAMENTO_FUTEBOL', 'Departamento de Futebol', 'Acesso completo ao plantel profissional, base, feminino, jogos e clubes', NOW(), NOW()),
    ('pg-historia-001', 'HISTORIA_PATRIMONIO', 'História & Patrimônio', 'Linha do tempo, ídolos, hino, símbolos, estádio e acervo de mantos', NOW(), NOW()),
    ('pg-comercial-001', 'COMERCIAL_SOCIOS', 'Comercial & Quadro Social', 'Gestão de patrocinadores, quadro de sócios e promoções do portal', NOW(), NOW())
ON CONFLICT (name) DO NOTHING;

INSERT INTO permission_group_permissions (group_id, permission)
VALUES
    ('pg-comunicacao-001', 'news.read'),
    ('pg-comunicacao-001', 'news.create'),
    ('pg-comunicacao-001', 'news.update'),
    ('pg-comunicacao-001', 'news.delete'),
    ('pg-comunicacao-001', 'promotions.read'),
    ('pg-comunicacao-001', 'promotions.create'),
    ('pg-comunicacao-001', 'promotions.update'),
    ('pg-comunicacao-001', 'promotions.delete'),
    ('pg-comunicacao-001', 'polls.read'),
    ('pg-comunicacao-001', 'polls.create'),
    ('pg-comunicacao-001', 'polls.update'),
    ('pg-comunicacao-001', 'polls.delete'),
    ('pg-comunicacao-001', 'newsletter.read'),
    ('pg-comunicacao-001', 'newsletter.delete'),

    ('pg-futebol-001', 'football.read'),
    ('pg-futebol-001', 'football.create'),
    ('pg-futebol-001', 'football.update'),
    ('pg-futebol-001', 'football.delete'),
    ('pg-futebol-001', 'youth.read'),
    ('pg-futebol-001', 'youth.create'),
    ('pg-futebol-001', 'youth.update'),
    ('pg-futebol-001', 'youth.delete'),
    ('pg-futebol-001', 'female.read'),
    ('pg-futebol-001', 'female.create'),
    ('pg-futebol-001', 'female.update'),
    ('pg-futebol-001', 'female.delete'),
    ('pg-futebol-001', 'matches.read'),
    ('pg-futebol-001', 'matches.create'),
    ('pg-futebol-001', 'matches.update'),
    ('pg-futebol-001', 'matches.delete'),
    ('pg-futebol-001', 'clubs.read'),
    ('pg-futebol-001', 'clubs.create'),
    ('pg-futebol-001', 'clubs.update'),
    ('pg-futebol-001', 'clubs.delete'),

    ('pg-historia-001', 'history.read'),
    ('pg-historia-001', 'history.create'),
    ('pg-historia-001', 'history.update'),
    ('pg-historia-001', 'history.delete'),
    ('pg-historia-001', 'idols.read'),
    ('pg-historia-001', 'idols.create'),
    ('pg-historia-001', 'idols.update'),
    ('pg-historia-001', 'idols.delete'),
    ('pg-historia-001', 'anthem.read'),
    ('pg-historia-001', 'anthem.create'),
    ('pg-historia-001', 'anthem.update'),
    ('pg-historia-001', 'symbols.read'),
    ('pg-historia-001', 'symbols.create'),
    ('pg-historia-001', 'symbols.update'),
    ('pg-historia-001', 'stadium.read'),
    ('pg-historia-001', 'stadium.update'),
    ('pg-historia-001', 'kits.read'),
    ('pg-historia-001', 'kits.create'),
    ('pg-historia-001', 'kits.update'),

    ('pg-comercial-001', 'sponsors.read'),
    ('pg-comercial-001', 'sponsors.create'),
    ('pg-comercial-001', 'sponsors.update'),
    ('pg-comercial-001', 'sponsors.delete'),
    ('pg-comercial-001', 'membership.read'),
    ('pg-comercial-001', 'membership.create'),
    ('pg-comercial-001', 'membership.update'),
    ('pg-comercial-001', 'promotions.read'),
    ('pg-comercial-001', 'promotions.create'),
    ('pg-comercial-001', 'promotions.update')
ON CONFLICT DO NOTHING;
