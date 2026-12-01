-- V54__create_workflow_executions.sql
-- Máquina de estados persistente (Transactional Outbox + Fila SKIP LOCKED + Backoff + DLT)

CREATE TABLE IF NOT EXISTS workflow_executions (
    id UUID PRIMARY KEY,
    workflow_type VARCHAR(60) NOT NULL,
    business_key VARCHAR(120) NOT NULL UNIQUE,
    current_step VARCHAR(60) NOT NULL,
    status VARCHAR(30) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_error TEXT,
    error_stack_trace TEXT,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    step_state JSONB NOT NULL DEFAULT '{}'::jsonb,
    trace_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_workflow_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'FAILED_RECOVERABLE', 'COMPLETED', 'DEAD_LETTER')
    )
);

CREATE INDEX IF NOT EXISTS idx_workflow_executions_poll
    ON workflow_executions (status, next_retry_at, created_at);

CREATE INDEX IF NOT EXISTS idx_workflow_executions_type_status
    ON workflow_executions (workflow_type, status);
