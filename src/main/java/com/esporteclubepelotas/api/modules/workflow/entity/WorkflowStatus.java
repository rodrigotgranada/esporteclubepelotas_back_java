package com.esporteclubepelotas.api.modules.workflow.entity;

public enum WorkflowStatus {
    PENDING,
    PROCESSING,
    FAILED_RECOVERABLE,
    COMPLETED,
    DEAD_LETTER
}
