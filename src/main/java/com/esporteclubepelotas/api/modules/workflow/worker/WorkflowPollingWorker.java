package com.esporteclubepelotas.api.modules.workflow.worker;

import com.esporteclubepelotas.api.common.observability.TraceContext;
import com.esporteclubepelotas.api.modules.workflow.service.WorkflowOrchestratorService;
import com.esporteclubepelotas.api.modules.workflow.service.WorkflowOrchestratorService.ClaimedWorkflowItem;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.Executor;

@Slf4j
@Component
public class WorkflowPollingWorker {

    private final WorkflowOrchestratorService orchestratorService;
    private final Executor workflowExecutor;
    private final boolean workerEnabled;
    private final int batchSize;

    public WorkflowPollingWorker(
            WorkflowOrchestratorService orchestratorService,
            @Qualifier("workflowExecutor") Executor workflowExecutor,
            @Value("${app.workflow.worker-enabled:true}") boolean workerEnabled,
            @Value("${app.workflow.batch-size:10}") int batchSize
    ) {
        this.orchestratorService = orchestratorService;
        this.workflowExecutor = workflowExecutor;
        this.workerEnabled = workerEnabled;
        this.batchSize = batchSize;
    }

    @Scheduled(
            initialDelayString = "${app.workflow.initial-delay-ms:3000}",
            fixedDelayString = "${app.workflow.poll-interval-ms:3000}"
    )
    public void pollAndDispatch() {
        if (!workerEnabled) {
            return;
        }
        try {
            List<ClaimedWorkflowItem> claimed = orchestratorService.claimEligibleBatch(batchSize);
            for (ClaimedWorkflowItem item : claimed) {
                workflowExecutor.execute(() ->
                        TraceContext.runWithTraceId(item.traceId(), () -> orchestratorService.processExecution(item.id()))
                );
            }
        } catch (Exception ex) {
            log.error("[WorkflowWorker] Erro ao consultar fila de workflows no PostgreSQL: {}", ex.getMessage(), ex);
        }
    }
}
