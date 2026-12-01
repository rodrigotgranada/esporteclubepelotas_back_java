package com.esporteclubepelotas.api.modules.workflow.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import com.esporteclubepelotas.api.modules.workflow.exception.NonRecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.exception.RecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.handler.WorkflowStepHandler;
import com.esporteclubepelotas.api.modules.workflow.repository.WorkflowExecutionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class WorkflowOrchestratorService {

    private static final int MAX_ERROR_MESSAGE_LENGTH = 1000;
    private static final int MAX_STACKTRACE_LENGTH = 4000;

    private final WorkflowExecutionRepository executionRepository;
    private final WorkflowBackoffCalculator backoffCalculator;
    private final TransactionTemplate requiresNewTx;
    private final Map<String, WorkflowStepHandler> stepRegistry = new ConcurrentHashMap<>();

    public record ClaimedWorkflowItem(UUID id, String traceId) {
    }

    private enum StepOutcome {
        CONTINUE,
        FINISHED
    }

    public WorkflowOrchestratorService(
            WorkflowExecutionRepository executionRepository,
            WorkflowBackoffCalculator backoffCalculator,
            PlatformTransactionManager transactionManager,
            List<WorkflowStepHandler> handlers
    ) {
        this.executionRepository = executionRepository;
        this.backoffCalculator = backoffCalculator;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        if (handlers != null) {
            for (WorkflowStepHandler handler : handlers) {
                stepRegistry.put(registryKey(handler.workflowType(), handler.stepName()), handler);
            }
        }
    }

    public List<ClaimedWorkflowItem> claimEligibleBatch(int batchSize) {
        int safeBatch = Math.max(1, Math.min(batchSize, 100));
        List<ClaimedWorkflowItem> claimed = requiresNewTx.execute(status -> {
            List<WorkflowExecution> locked = executionRepository.lockNextEligibleBatch(Instant.now(), safeBatch);
            for (WorkflowExecution item : locked) {
                item.setStatus(WorkflowStatus.PROCESSING);
                item.setAttempts(item.getAttempts() + 1);
            }
            executionRepository.saveAll(locked);
            return locked.stream()
                    .map(e -> new ClaimedWorkflowItem(e.getId(), e.getTraceId()))
                    .toList();
        });
        return claimed != null ? claimed : List.of();
    }

    public void processExecution(UUID executionId) {
        while (true) {
            StepOutcome outcome;
            try {
                outcome = requiresNewTx.execute(status -> executeCurrentStep(executionId));
            } catch (Throwable ex) {
                requiresNewTx.executeWithoutResult(status -> recordFailure(executionId, ex));
                return;
            }
            if (outcome == null || outcome == StepOutcome.FINISHED) {
                return;
            }
        }
    }

    private StepOutcome executeCurrentStep(UUID executionId) {
        WorkflowExecution execution = executionRepository.findById(executionId)
                .orElseThrow(() -> new NonRecoverableWorkflowException("Workflow não encontrado: " + executionId));

        if (execution.getStatus() == WorkflowStatus.COMPLETED || execution.getStatus() == WorkflowStatus.DEAD_LETTER) {
            return StepOutcome.FINISHED;
        }

        String stepKey = registryKey(execution.getWorkflowType(), execution.getCurrentStep());
        WorkflowStepHandler handler = stepRegistry.get(stepKey);
        if (handler == null) {
            throw new NonRecoverableWorkflowException(
                    "Handler não registrado para workflow=" + execution.getWorkflowType()
                            + ", step=" + execution.getCurrentStep());
        }

        log.info("[Workflow] Executando etapa '{}' (attempt {}/{}) para businessKey='{}'.",
                execution.getCurrentStep(), execution.getAttempts(),
                execution.getMaxAttempts(), execution.getBusinessKey());

        handler.execute(execution);

        String nextStep = handler.nextStep();
        if (nextStep == null || nextStep.isBlank()) {
            execution.setStatus(WorkflowStatus.COMPLETED);
            execution.setLastError(null);
            execution.setErrorStackTrace(null);
            executionRepository.save(execution);
            log.info("[Workflow] Concluído com sucesso '{}' (businessKey='{}').",
                    execution.getWorkflowType(), execution.getBusinessKey());
            return StepOutcome.FINISHED;
        }

        execution.setCurrentStep(nextStep);
        executionRepository.save(execution);
        log.info("[Workflow] Checkpoint salvo -> próxima etapa '{}' (businessKey='{}').",
                nextStep, execution.getBusinessKey());
        return StepOutcome.CONTINUE;
    }

    private void recordFailure(UUID executionId, Throwable ex) {
        WorkflowExecution execution = executionRepository.findById(executionId).orElse(null);
        if (execution == null) {
            return;
        }

        boolean recoverable = isRecoverable(ex);
        String errorSummary = truncate(extractMessage(ex), MAX_ERROR_MESSAGE_LENGTH);
        String stackSummary = truncate(extractStackTrace(ex), MAX_STACKTRACE_LENGTH);

        execution.setLastError(errorSummary);
        execution.setErrorStackTrace(stackSummary);

        if (!recoverable || execution.getAttempts() >= execution.getMaxAttempts()) {
            execution.setStatus(WorkflowStatus.DEAD_LETTER);
            executionRepository.save(execution);
            log.error("[Workflow][DLT] Movido para DEAD_LETTER na etapa '{}' (attempt {}/{}, recoverable={}): {}",
                    execution.getCurrentStep(), execution.getAttempts(),
                    execution.getMaxAttempts(), recoverable, errorSummary);
            return;
        }

        Instant nextRetryAt = backoffCalculator.computeNextRetryAt(execution.getAttempts(), Instant.now());
        execution.setStatus(WorkflowStatus.FAILED_RECOVERABLE);
        execution.setNextRetryAt(nextRetryAt);
        executionRepository.save(execution);
        log.warn("[Workflow][Retry] Falha recuperável na etapa '{}' (attempt {}/{}). Próxima tentativa em {}: {}",
                execution.getCurrentStep(), execution.getAttempts(),
                execution.getMaxAttempts(), nextRetryAt, errorSummary);
    }

    private boolean isRecoverable(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof NonRecoverableWorkflowException
                    || cursor instanceof BusinessException
                    || cursor instanceof ResourceNotFoundException
                    || cursor instanceof IllegalArgumentException) {
                return false;
            }
            if (cursor instanceof RecoverableWorkflowException
                    || cursor instanceof ResourceAccessException
                    || cursor instanceof TransientDataAccessException) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return true;
    }

    private String registryKey(String workflowType, String stepName) {
        return workflowType + "::" + stepName;
    }

    private String extractMessage(Throwable ex) {
        String msg = ex.getMessage();
        return (msg != null && !msg.isBlank()) ? ex.getClass().getSimpleName() + ": " + msg : ex.getClass().getName();
    }

    private String extractStackTrace(Throwable ex) {
        StringWriter sw = new StringWriter();
        ex.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) return value;
        return value.substring(0, maxLen) + "... [truncated]";
    }
}
