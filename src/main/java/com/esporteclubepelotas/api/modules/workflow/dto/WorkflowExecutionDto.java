package com.esporteclubepelotas.api.modules.workflow.dto;

import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowExecutionDto {

    private UUID id;
    private String workflowType;
    private String businessKey;
    private String currentStep;
    private WorkflowStatus status;
    private int attempts;
    private int maxAttempts;
    private Instant nextRetryAt;
    private String lastError;
    private String errorStackTrace;
    private Map<String, Object> payload;
    private Map<String, Object> stepState;
    private String traceId;
    private Instant createdAt;
    private Instant updatedAt;

    public static WorkflowExecutionDto fromEntity(WorkflowExecution entity, boolean includeDetails) {
        return WorkflowExecutionDto.builder()
                .id(entity.getId())
                .workflowType(entity.getWorkflowType())
                .businessKey(entity.getBusinessKey())
                .currentStep(entity.getCurrentStep())
                .status(entity.getStatus())
                .attempts(entity.getAttempts())
                .maxAttempts(entity.getMaxAttempts())
                .nextRetryAt(entity.getNextRetryAt())
                .lastError(entity.getLastError())
                .errorStackTrace(includeDetails ? entity.getErrorStackTrace() : null)
                .payload(includeDetails ? entity.getPayload() : null)
                .stepState(includeDetails ? entity.getStepState() : null)
                .traceId(entity.getTraceId())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
