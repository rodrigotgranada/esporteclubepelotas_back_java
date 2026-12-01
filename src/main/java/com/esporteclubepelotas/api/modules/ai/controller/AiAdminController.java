package com.esporteclubepelotas.api.modules.ai.controller;

import com.esporteclubepelotas.api.common.dto.PageResponseDto;
import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.ai.dto.*;
import com.esporteclubepelotas.api.modules.ai.entity.AiPendingActionStatus;
import com.esporteclubepelotas.api.modules.ai.llm.LlmGatewayService;
import com.esporteclubepelotas.api.modules.ai.service.AgentOrchestratorService;
import com.esporteclubepelotas.api.modules.ai.service.AiMetricsService;
import com.esporteclubepelotas.api.modules.ai.service.AiPendingActionService;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.setting.service.SettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/ai/assistant/admin")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "AI Copilot & Metrics Admin", description = "Copiloto pós-jogo (Human-in-the-Loop) e métricas de IA")
public class AiAdminController {

    private final AgentOrchestratorService orchestratorService;
    private final AiPendingActionService pendingActionService;
    private final AiMetricsService metricsService;
    private final SettingService settingService;
    private final LlmGatewayService llmGatewayService;

    @PostMapping("/post-match-draft")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'EDITOR')")
    @AuditLog(module = "AI_COPILOT", action = "CREATE_DRAFT_PROPOSAL", description = "Geração de proposta de rascunho pós-jogo pela IA aguardando aprovação humana")
    @Operation(summary = "Solicita rascunho pós-jogo à IA (cria ação AGUARDANDO_APROVACAO sem alterar news_articles)")
    public ResponseEntity<AiChatResponseDto> requestPostMatchDraft(
            @Valid @RequestBody AiPostMatchDraftRequestDto request,
            @CurrentUser UserPrincipal principal
    ) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("matchId", request.getMatchId().toString());
        if (request.getCategoryId() != null) {
            metadata.put("categoryId", request.getCategoryId());
        }

        String prompt = String.format(
                "Gerar rascunho resumo pós-jogo da partida %s com tom %s.",
                request.getMatchId(),
                request.getTone()
        );
        AiChatResponseDto response = orchestratorService.handleAdminCopilot(prompt, principal.getId(), metadata);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/actions")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'EDITOR')")
    @Operation(summary = "Lista ações propostas pela IA (ex.: AGUARDANDO_APROVACAO)")
    public ResponseEntity<PageResponseDto<AiPendingActionDto>> listPendingActions(
            @RequestParam(required = false) AiPendingActionStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(pendingActionService.listActions(status, page, limit));
    }

    @PostMapping("/actions/{actionId}/approve")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'EDITOR')")
    @AuditLog(module = "AI_COPILOT", action = "APPROVE_ACTION", description = "Aprovação humana de ação gerada pela IA criando rascunho oficial")
    @Operation(summary = "Aprova manualmente ação da IA e grava rascunho oficial em news_articles")
    public ResponseEntity<AiPendingActionDto> approveAction(
            @PathVariable UUID actionId,
            @RequestBody(required = false) AiActionReviewRequestDto request,
            @CurrentUser UserPrincipal principal
    ) {
        String categoryId = request != null ? request.getCategoryId() : null;
        String notes = request != null ? request.getNotes() : null;
        return ResponseEntity.ok(pendingActionService.approveAction(actionId, principal.getId(), categoryId, notes));
    }

    @PostMapping("/actions/{actionId}/reject")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN', 'EDITOR')")
    @AuditLog(module = "AI_COPILOT", action = "REJECT_ACTION", description = "Rejeição humana de proposta gerada pela IA")
    @Operation(summary = "Rejeita proposta da IA sem publicar nem criar matéria")
    public ResponseEntity<AiPendingActionDto> rejectAction(
            @PathVariable UUID actionId,
            @RequestBody(required = false) AiActionReviewRequestDto request,
            @CurrentUser UserPrincipal principal
    ) {
        String notes = request != null ? request.getNotes() : null;
        return ResponseEntity.ok(pendingActionService.rejectAction(actionId, principal.getId(), notes));
    }

    @PutMapping("/toggle")
    @PreAuthorize("hasRole('OWNER')")
    @AuditLog(module = "AI_COPILOT", action = "TOGGLE_ASSISTANT", description = "Ativação/desativação global do Assistente do Lobão pelo Proprietário")
    @Operation(summary = "Ativa ou desativa globalmente o Assistente de IA no portal público (exclusivo OWNER)")
    public ResponseEntity<Map<String, Boolean>> toggleAssistant(
            @Valid @RequestBody AiAssistantToggleRequestDto request
    ) {
        boolean updated = settingService.setAiAssistantEnabled(Boolean.TRUE.equals(request.getEnabled()));
        return ResponseEntity.ok(Map.of("enabled", updated));
    }

    @PutMapping("/provider")
    @PreAuthorize("hasRole('OWNER')")
    @AuditLog(module = "AI_COPILOT", action = "SWITCH_PROVIDER", description = "Troca de provedor LLM (MOCK, GEMINI ou GROQ) pelo Proprietário")
    @Operation(summary = "Alterna em tempo real o provedor de IA (MOCK, GEMINI ou GROQ) sem expor chaves (exclusivo OWNER)")
    public ResponseEntity<Map<String, Object>> switchProvider(
            @Valid @RequestBody AiProviderUpdateRequestDto request
    ) {
        String updated = settingService.setAiProvider(request.getProvider());
        llmGatewayService.resetCircuitBreaker();
        return ResponseEntity.ok(Map.of(
                "activeProvider", updated,
                "activeModel", llmGatewayService.getActiveModelName(),
                "geminiConfigured", llmGatewayService.isGeminiConfigured(),
                "groqConfigured", llmGatewayService.isGroqConfigured()
        ));
    }

    @GetMapping("/metrics/summary")
    @PreAuthorize("hasAnyRole('OWNER', 'ADMIN')")
    @Operation(summary = "Resumo gerencial e série diária FinOps das execuções de IA")
    public ResponseEntity<AiMetricsSummaryDto> getMetricsSummary(
            @RequestParam(defaultValue = "14") int days
    ) {
        return ResponseEntity.ok(metricsService.getSummary(days));
    }
}
