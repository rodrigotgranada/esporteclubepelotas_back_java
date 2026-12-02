-- V60: Suporte a múltiplas roles por usuário (user_roles) e controle de acesso ao painel /gestao (can_access_admin)

ALTER TABLE roles
    ADD COLUMN IF NOT EXISTS can_access_admin BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE roles
SET can_access_admin = TRUE
WHERE UPPER(name) IN ('OWNER', 'ADMIN', 'EDITOR', 'HISTORY');

CREATE TABLE IF NOT EXISTS user_roles (
    user_id VARCHAR(36) NOT NULL,
    role_id VARCHAR(36) NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_user_roles_user_id ON user_roles(user_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role_id ON user_roles(role_id);

INSERT INTO user_roles (user_id, role_id)
SELECT id, role_id
FROM users
WHERE role_id IS NOT NULL
ON CONFLICT DO NOTHING;

ALTER TABLE users
    ALTER COLUMN role_id DROP NOT NULL;
