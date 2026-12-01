package com.esporteclubepelotas.api.modules.workflow.service;

import com.esporteclubepelotas.api.common.observability.TraceContext;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import com.esporteclubepelotas.api.modules.workflow.repository.WorkflowExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowOutboxService {

    private static final int DEFAULT_MAX_ATTEMPTS = 5;

    private final WorkflowExecutionRepository executionRepository;

    /**
     * Transactional Outbox: persiste o início do workflow na mesma transação da regra de negócio,
     * garantindo idempotência estrita via businessKey único.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public WorkflowExecution enqueueIdempotent(
            String workflowType,
            String businessKey,
            String initialStep,
            Map<String, Object> payload,
            Integer maxAttempts
    ) {
        Optional<WorkflowExecution> existing = executionRepository.findByBusinessKey(businessKey);
        if (existing.isPresent()) {
            log.info("[WorkflowOutbox] Execução idempotente já existente para businessKey='{}' (status={}).",
                    businessKey, existing.get().getStatus());
            return existing.get();
        }

        WorkflowExecution execution = WorkflowExecution.builder()
                .workflowType(workflowType)
                .businessKey(businessKey)
                .currentStep(initialStep)
                .status(WorkflowStatus.PENDING)
                .attempts(0)
                .maxAttempts(maxAttempts != null && maxAttempts > 0 ? maxAttempts : DEFAULT_MAX_ATTEMPTS)
                .nextRetryAt(Instant.now())
                .payload(payload != null ? new HashMap<>(payload) : new HashMap<>())
                .stepState(new HashMap<>())
                .traceId(TraceContext.currentOrNew())
                .build();

        WorkflowExecution saved = executionRepository.save(execution);
        log.info("[WorkflowOutbox] Enfileirado workflow '{}' (id={}, businessKey={}, step={}).",
                workflowType, saved.getId(), businessKey, initialStep);
        return saved;
    }
}
