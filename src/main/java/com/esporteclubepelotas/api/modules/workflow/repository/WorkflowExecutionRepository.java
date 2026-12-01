package com.esporteclubepelotas.api.modules.workflow.repository;

import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WorkflowExecutionRepository extends JpaRepository<WorkflowExecution, UUID> {

    Optional<WorkflowExecution> findByBusinessKey(String businessKey);

    Page<WorkflowExecution> findByStatusOrderByUpdatedAtDesc(WorkflowStatus status, Pageable pageable);

    Page<WorkflowExecution> findByWorkflowTypeAndStatusOrderByUpdatedAtDesc(
            String workflowType,
            WorkflowStatus status,
            Pageable pageable
    );

    Page<WorkflowExecution> findByWorkflowTypeOrderByUpdatedAtDesc(String workflowType, Pageable pageable);

    Page<WorkflowExecution> findAllByOrderByUpdatedAtDesc(Pageable pageable);

    /**
     * Consulta nativa PostgreSQL com SELECT ... FOR UPDATE SKIP LOCKED para consumo seguro
     * em múltiplos workers/réplicas sem contenção ou duplicidade.
     */
    @Query(value = """
            SELECT * FROM workflow_executions
            WHERE status IN ('PENDING', 'FAILED_RECOVERABLE')
              AND next_retry_at <= :now
            ORDER BY next_retry_at ASC, created_at ASC
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<WorkflowExecution> lockNextEligibleBatch(@Param("now") Instant now, @Param("limit") int limit);
}
