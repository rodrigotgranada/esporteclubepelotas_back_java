-- V55__create_ai_assistant_tables.sql
-- Tabelas de Observabilidade/Métricas de IA e Ações Pendentes (Human-in-the-Loop)

CREATE TABLE IF NOT EXISTS ai_execution_metrics (
    id UUID PRIMARY KEY,
    trace_id VARCHAR(64),
    prompt_version VARCHAR(40) NOT NULL,
    model_name VARCHAR(80) NOT NULL,
    provider VARCHAR(40) NOT NULL,
    latency_ms BIGINT NOT NULL DEFAULT 0,
    ttft_ms BIGINT,
    input_tokens INT NOT NULL DEFAULT 0,
    output_tokens INT NOT NULL DEFAULT 0,
    total_tokens INT NOT NULL DEFAULT 0,
    estimated_cost_usd NUMERIC(12,6) NOT NULL DEFAULT 0,
    tool_name VARCHAR(80),
    tool_execution_success BOOLEAN NOT NULL DEFAULT FALSE,
    guardrail_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    guardrail_reason VARCHAR(255),
    fallback_used BOOLEAN NOT NULL DEFAULT FALSE,
    groundedness_score NUMERIC(4,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ai_metrics_created_at ON ai_execution_metrics (created_at);
CREATE INDEX IF NOT EXISTS idx_ai_metrics_trace_id ON ai_execution_metrics (trace_id);

CREATE TABLE IF NOT EXISTS ai_pending_actions (
    id UUID PRIMARY KEY,
    trace_id VARCHAR(64),
    action_type VARCHAR(60) NOT NULL,
    target_match_id UUID,
    status VARCHAR(30) NOT NULL,
    proposed_title VARCHAR(200) NOT NULL,
    proposed_subtitle VARCHAR(300),
    proposed_summary VARCHAR(500),
    proposed_content JSONB NOT NULL DEFAULT '{}'::jsonb,
    category_id VARCHAR(64),
    requested_by_user_id VARCHAR(36),
    reviewed_by_user_id VARCHAR(36),
    created_news_article_id UUID,
    review_notes VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT chk_ai_pending_action_status CHECK (
        status IN ('AGUARDANDO_APROVACAO', 'APROVADO', 'REJEITADO')
    )
);

CREATE INDEX IF NOT EXISTS idx_ai_pending_actions_status ON ai_pending_actions (status, created_at);
