-- V70__add_poll_public_voting_and_voters.sql
-- Permite configurar enquetes abertas com ou sem identificação obrigatória
-- quando o login público estiver desativado, mantendo proteção anti-spam
-- (1 voto por navegador + limite de 5 votos por IP por enquete).

ALTER TABLE polls
    ADD COLUMN IF NOT EXISTS require_identification BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE poll_votes
    ALTER COLUMN user_id DROP NOT NULL;

ALTER TABLE poll_votes
    ADD COLUMN IF NOT EXISTS voter_name VARCHAR(120),
    ADD COLUMN IF NOT EXISTS voter_token_hash VARCHAR(64),
    ADD COLUMN IF NOT EXISTS voter_ip_hash VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS uk_poll_votes_poll_voter_token
    ON poll_votes (poll_id, voter_token_hash)
    WHERE voter_token_hash IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_poll_votes_poll_ip
    ON poll_votes (poll_id, voter_ip_hash)
    WHERE voter_ip_hash IS NOT NULL;
