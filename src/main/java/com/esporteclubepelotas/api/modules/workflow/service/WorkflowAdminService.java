package com.esporteclubepelotas.api.modules.workflow.service;

import com.esporteclubepelotas.api.common.dto.PageResponseDto;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.observability.TraceContext;
import com.esporteclubepelotas.api.modules.workflow.dto.WorkflowExecutionDto;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import com.esporteclubepelotas.api.modules.workflow.repository.WorkflowExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowAdminService {

    private final WorkflowExecutionRepository executionRepository;

    @Transactional(readOnly = true)
    public PageResponseDto<WorkflowExecutionDto> listExecutions(
            WorkflowStatus status,
            String workflowType,
            int page,
            int limit
    ) {
        int safePage = Math.max(1, page);
        int safeLimit = Math.min(100, Math.max(1, limit));
        PageRequest pageable = PageRequest.of(safePage - 1, safeLimit);

        String cleanType = (workflowType != null && !workflowType.isBlank()) ? workflowType.trim() : null;
        Page<WorkflowExecution> result;
        if (cleanType != null && status != null) {
            result = executionRepository.findByWorkflowTypeAndStatusOrderByUpdatedAtDesc(cleanType, status, pageable);
        } else if (cleanType != null) {
            result = executionRepository.findByWorkflowTypeOrderByUpdatedAtDesc(cleanType, pageable);
        } else if (status != null) {
            result = executionRepository.findByStatusOrderByUpdatedAtDesc(status, pageable);
        } else {
            result = executionRepository.findAllByOrderByUpdatedAtDesc(pageable);
        }

        return PageResponseDto.<WorkflowExecutionDto>builder()
                .data(result.getContent().stream().map(e -> WorkflowExecutionDto.fromEntity(e, false)).toList())
                .total(result.getTotalElements())
                .page(safePage)
                .limit(safeLimit)
                .build();
    }

    @Transactional(readOnly = true)
    public WorkflowExecutionDto getExecution(UUID id) {
        WorkflowExecution execution = executionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow não encontrado: " + id));
        return WorkflowExecutionDto.fromEntity(execution, true);
    }

    @Transactional
    public WorkflowExecutionDto reprocessExecution(UUID id, boolean resetAttempts) {
        WorkflowExecution execution = executionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow não encontrado: " + id));

        if (execution.getStatus() == WorkflowStatus.PROCESSING) {
            throw new BusinessException("Workflow já está em processamento no momento.");
        }
        if (execution.getStatus() == WorkflowStatus.COMPLETED) {
            throw new BusinessException("Workflow já concluído com sucesso e não pode ser reprocessado.");
        }

        execution.setStatus(WorkflowStatus.PENDING);
        execution.setNextRetryAt(Instant.now());
        if (resetAttempts || execution.getAttempts() >= execution.getMaxAttempts()) {
            execution.setAttempts(0);
        }
        String currentTrace = TraceContext.currentTraceId();
        if (currentTrace != null && !currentTrace.isBlank()) {
            execution.setTraceId(currentTrace);
        }

        WorkflowExecution saved = executionRepository.save(execution);
        log.info("[WorkflowAdmin] Reprocessamento manual agendado (id={}, businessKey={}, checkpoint={}, resetAttempts={}).",
                saved.getId(), saved.getBusinessKey(), saved.getCurrentStep(), resetAttempts);
        return WorkflowExecutionDto.fromEntity(saved, true);
    }
}
