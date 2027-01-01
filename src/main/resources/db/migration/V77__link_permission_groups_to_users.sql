-- V77: Vincula Grupos de Permissões diretamente aos usuários (N:N) e adiciona flag de acesso ao painel /gestao

ALTER TABLE permission_groups
    ADD COLUMN IF NOT EXISTS can_access_admin BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS user_permission_groups (
    user_id  VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    group_id VARCHAR(36) NOT NULL REFERENCES permission_groups(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, group_id)
);

CREATE INDEX IF NOT EXISTS idx_user_permission_groups_group_id
    ON user_permission_groups (group_id);
