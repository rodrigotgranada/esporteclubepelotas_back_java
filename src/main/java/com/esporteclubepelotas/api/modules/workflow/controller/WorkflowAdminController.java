package com.esporteclubepelotas.api.modules.workflow.controller;

import com.esporteclubepelotas.api.common.dto.PageResponseDto;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.workflow.dto.WorkflowExecutionDto;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import com.esporteclubepelotas.api.modules.workflow.service.WorkflowAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/admin/workflows")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
@Tag(name = "Workflows & DLT", description = "Monitoramento de execuções assíncronas, Dead Letter e reprocessamento")
public class WorkflowAdminController {

    private final WorkflowAdminService workflowAdminService;

    @GetMapping
    @Operation(summary = "Lista execuções de workflows com filtro opcional por status e tipo")
    public ResponseEntity<PageResponseDto<WorkflowExecutionDto>> listExecutions(
            @RequestParam(required = false) WorkflowStatus status,
            @RequestParam(required = false) String workflowType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(workflowAdminService.listExecutions(status, workflowType, page, limit));
    }

    @GetMapping("/dead-letter")
    @Operation(summary = "Lista execuções movidas para Dead Letter (DLT)")
    public ResponseEntity<PageResponseDto<WorkflowExecutionDto>> listDeadLetter(
            @RequestParam(required = false) String workflowType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(
                workflowAdminService.listExecutions(WorkflowStatus.DEAD_LETTER, workflowType, page, limit)
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalha um workflow incluindo payload, stepState, erro e stack trace")
    public ResponseEntity<WorkflowExecutionDto> getExecution(@PathVariable UUID id) {
        return ResponseEntity.ok(workflowAdminService.getExecution(id));
    }

    @PostMapping("/{id}/reprocess")
    @AuditLog(module = "WORKFLOW", action = "REPROCESS", description = "Reprocessamento manual de workflow a partir do último checkpoint")
    @Operation(summary = "Reenfileira item em DEAD_LETTER ou FAILED_RECOVERABLE a partir do último checkpoint")
    public ResponseEntity<WorkflowExecutionDto> reprocessExecution(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean resetAttempts
    ) {
        return ResponseEntity.ok(workflowAdminService.reprocessExecution(id, resetAttempts));
    }
}
