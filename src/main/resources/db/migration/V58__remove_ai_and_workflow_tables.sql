-- V58__remove_ai_and_workflow_tables.sql

DROP TABLE IF EXISTS ai_pending_actions CASCADE;
DROP TABLE IF EXISTS ai_execution_metrics CASCADE;
DROP TABLE IF EXISTS workflow_executions CASCADE;

ALTER TABLE settings
    DROP COLUMN IF EXISTS ai_assistant_enabled,
    DROP COLUMN IF EXISTS ai_provider;
