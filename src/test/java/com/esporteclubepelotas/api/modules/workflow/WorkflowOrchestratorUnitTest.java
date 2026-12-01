package com.esporteclubepelotas.api.modules.workflow;

import com.esporteclubepelotas.api.common.observability.TraceContext;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import com.esporteclubepelotas.api.modules.workflow.exception.NonRecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.exception.RecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.handler.WorkflowStepHandler;
import com.esporteclubepelotas.api.modules.workflow.repository.WorkflowExecutionRepository;
import com.esporteclubepelotas.api.modules.workflow.service.WorkflowBackoffCalculator;
import com.esporteclubepelotas.api.modules.workflow.service.WorkflowOrchestratorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowOrchestratorUnitTest {

    @Mock
    private WorkflowExecutionRepository executionRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private WorkflowStepHandler step1;

    @Mock
    private WorkflowStepHandler step2;

    @Mock
    private WorkflowStepHandler step3;

    private WorkflowBackoffCalculator backoffCalculator;
    private WorkflowOrchestratorService orchestrator;
    private UUID executionId;
    private WorkflowExecution execution;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());

        lenient().when(step1.workflowType()).thenReturn("TEST_FLOW");
        lenient().when(step1.stepName()).thenReturn("STEP_1");
        lenient().when(step1.nextStep()).thenReturn("STEP_2");

        lenient().when(step2.workflowType()).thenReturn("TEST_FLOW");
        lenient().when(step2.stepName()).thenReturn("STEP_2");
        lenient().when(step2.nextStep()).thenReturn("STEP_3");

        lenient().when(step3.workflowType()).thenReturn("TEST_FLOW");
        lenient().when(step3.stepName()).thenReturn("STEP_3");
        lenient().when(step3.nextStep()).thenReturn(null);

        backoffCalculator = new WorkflowBackoffCalculator(15, 1800);
        orchestrator = new WorkflowOrchestratorService(
                executionRepository,
                backoffCalculator,
                transactionManager,
                List.of(step1, step2, step3)
        );

        executionId = UUID.randomUUID();
        execution = WorkflowExecution.builder()
                .id(executionId)
                .workflowType("TEST_FLOW")
                .businessKey("KEY-1")
                .currentStep("STEP_1")
                .status(WorkflowStatus.PROCESSING)
                .attempts(1)
                .maxAttempts(3)
                .nextRetryAt(Instant.now())
                .traceId("trace-unit-123")
                .build();

        lenient().when(executionRepository.findById(executionId)).thenReturn(Optional.of(execution));
        lenient().when(executionRepository.save(any(WorkflowExecution.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Deve executar fluxo completo STEP_1 -> STEP_2 -> STEP_3 -> COMPLETED")
    void shouldCompleteAllStepsHappyPath() {
        orchestrator.processExecution(executionId);

        assertThat(execution.getStatus()).isEqualTo(WorkflowStatus.COMPLETED);
        assertThat(execution.getLastError()).isNull();
        verify(step1, times(1)).execute(execution);
        verify(step2, times(1)).execute(execution);
        verify(step3, times(1)).execute(execution);
    }

    @Test
    @DisplayName("Falha recuperável na STEP_2 deve manter checkpoint STEP_2, aplicar backoff e retomar sem repetir STEP_1")
    void shouldResumeFromStep2WithoutRepeatingStep1AfterRecoverableFailure() {
        doThrow(new RecoverableWorkflowException("Timeout Resend"))
                .doNothing()
                .when(step2).execute(any(WorkflowExecution.class));

        // Tentativa 1: STEP_1 conclui e grava checkpoint STEP_2; STEP_2 falha
        orchestrator.processExecution(executionId);

        assertThat(execution.getStatus()).isEqualTo(WorkflowStatus.FAILED_RECOVERABLE);
        assertThat(execution.getCurrentStep()).isEqualTo("STEP_2");
        assertThat(execution.getLastError()).contains("Timeout Resend");
        assertThat(execution.getNextRetryAt()).isAfter(Instant.now().plusSeconds(10));

        // Simula nova tentativa após worker recapturar o item
        execution.setStatus(WorkflowStatus.PROCESSING);
        execution.setAttempts(2);
        orchestrator.processExecution(executionId);

        assertThat(execution.getStatus()).isEqualTo(WorkflowStatus.COMPLETED);
        verify(step1, times(1)).execute(any());
        verify(step2, times(2)).execute(any());
        verify(step3, times(1)).execute(any());
    }

    @Test
    @DisplayName("Deve mover para DEAD_LETTER ao esgotar maxAttempts ou ao lançar erro não recuperável")
    void shouldMoveToDeadLetterOnExhaustionAndNonRecoverableError() {
        execution.setAttempts(3);
        execution.setMaxAttempts(3);
        doThrow(new RecoverableWorkflowException("Falha persistente")).when(step2).execute(any());

        orchestrator.processExecution(executionId);

        assertThat(execution.getStatus()).isEqualTo(WorkflowStatus.DEAD_LETTER);
        assertThat(execution.getCurrentStep()).isEqualTo("STEP_2");
        assertThat(execution.getErrorStackTrace()).contains("RecoverableWorkflowException");

        // Caso não recuperável na tentativa 1 vai direto para DEAD_LETTER sem retry
        WorkflowExecution nonRecExec = WorkflowExecution.builder()
                .id(executionId)
                .workflowType("TEST_FLOW")
                .businessKey("KEY-2")
                .currentStep("STEP_1")
                .status(WorkflowStatus.PROCESSING)
                .attempts(1)
                .maxAttempts(5)
                .build();
        when(executionRepository.findById(executionId)).thenReturn(Optional.of(nonRecExec));
        doThrow(new NonRecoverableWorkflowException("Payload inválido")).when(step1).execute(any());

        orchestrator.processExecution(executionId);

        assertThat(nonRecExec.getStatus()).isEqualTo(WorkflowStatus.DEAD_LETTER);
        assertThat(nonRecExec.getAttempts()).isEqualTo(1);
    }

    @Test
    @DisplayName("Backoff exponencial deve dobrar intervalo a cada tentativa e respeitar teto máximo")
    void shouldComputeExponentialBackoffWithCap() {
        assertThat(backoffCalculator.computeDelaySeconds(1)).isEqualTo(15);
        assertThat(backoffCalculator.computeDelaySeconds(2)).isEqualTo(30);
        assertThat(backoffCalculator.computeDelaySeconds(3)).isEqualTo(60);
        assertThat(backoffCalculator.computeDelaySeconds(4)).isEqualTo(120);
        assertThat(backoffCalculator.computeDelaySeconds(10)).isEqualTo(1800);
    }

    @Test
    @DisplayName("TraceContext deve propagar traceId para o MDC durante execução e limpar no finally")
    void shouldPropagateAndCleanMdcTraceId() {
        MDC.clear();
        TraceContext.runWithTraceId("trace-worker-1908", () ->
                assertThat(MDC.get(TraceContext.TRACE_ID_KEY)).isEqualTo("trace-worker-1908")
        );
        assertThat(MDC.get(TraceContext.TRACE_ID_KEY)).isNull();
    }
}
