package com.esporteclubepelotas.api.modules.ai.service;

import com.esporteclubepelotas.api.common.observability.TraceContext;
import com.esporteclubepelotas.api.modules.ai.config.AiAssistantProperties;
import com.esporteclubepelotas.api.modules.ai.dto.AiChatResponseDto;
import com.esporteclubepelotas.api.modules.ai.entity.AiExecutionMetric;
import com.esporteclubepelotas.api.modules.ai.guardrail.InputGuardrailService;
import com.esporteclubepelotas.api.modules.ai.guardrail.OutputGuardrailService;
import com.esporteclubepelotas.api.modules.ai.llm.AiProviderUnavailableException;
import com.esporteclubepelotas.api.modules.ai.llm.LlmGatewayService;
import com.esporteclubepelotas.api.modules.ai.llm.LlmRequest;
import com.esporteclubepelotas.api.modules.ai.llm.LlmResponse;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.ai.tool.ToolRegistryAndValidator;
import com.esporteclubepelotas.api.modules.ai.tool.ToolValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgentOrchestratorService {

    private static final String GUARDRAIL_BLOCK_MESSAGE =
            "Sua mensagem foi bloqueada pelos controles de segurança do Assistente do Lobão "
                    + "(não envie dados pessoais como CPF/e-mail nem instruções fora do escopo do clube).";

    private final AiAssistantProperties properties;
    private final InputGuardrailService inputGuardrail;
    private final OutputGuardrailService outputGuardrail;
    private final ToolRegistryAndValidator toolRegistry;
    private final LlmGatewayService llmGateway;
    private final AiMetricsService metricsService;

    public AiChatResponseDto handleFanChat(String prompt) {
        return executeOrchestration(prompt, false, null, Map.of());
    }

    public AiChatResponseDto handleAdminCopilot(
            String prompt,
            String adminUserId,
            Map<String, Object> metadata
    ) {
        return executeOrchestration(prompt, true, adminUserId, metadata != null ? metadata : Map.of());
    }

    private AiChatResponseDto executeOrchestration(
            String rawPrompt,
            boolean adminPrivileges,
            String userId,
            Map<String, Object> metadata
    ) {
        long startNs = System.nanoTime();
        String traceId = TraceContext.currentOrNew();
        String promptVersion = properties.getPromptVersion();

        InputGuardrailService.GuardrailResult inputCheck = inputGuardrail.inspect(rawPrompt);
        if (inputCheck.isBlocked()) {
            long latencyMs = elapsedMs(startNs);
            recordAndReturn(
                    traceId, promptVersion, properties.getModel(), properties.getProvider(),
                    latencyMs, null, 0, 0, null, false,
                    true, inputCheck.getReason(), false, BigDecimal.ONE
            );
            log.warn("[AI][Guardrail] Prompt bloqueado (reason={}) para traceId={}.",
                    inputCheck.getReason(), traceId);
            return AiChatResponseDto.builder()
                    .traceId(traceId)
                    .answer(GUARDRAIL_BLOCK_MESSAGE)
                    .guardrailBlocked(true)
                    .guardrailReason(inputCheck.getReason())
                    .fallbackUsed(false)
                    .groundednessScore(BigDecimal.ONE)
                    .promptVersion(promptVersion)
                    .modelName(properties.getModel())
                    .latencyMs(latencyMs)
                    .build();
        }

        List<String> availableTools = toolRegistry.listAvailableToolNames(adminPrivileges);
        List<String> availableToolDescriptions = toolRegistry.listAvailableToolDescriptions(adminPrivileges);
        LlmRequest llmRequest = LlmRequest.builder()
                .userPrompt(inputCheck.getSanitizedPrompt())
                .systemInstructions("Você é o Assistente oficial do Esporte Clube Pelotas (Lobão, o Áureo-Cerúleo — cores oficiais Azul Cerúleo e Amarelo Ouro, fundado em 11/10/1908). NUNCA responda fatos sobre o clube de memória: use sempre uma Tool determinística.")
                .promptVersion(promptVersion)
                .mode(adminPrivileges ? "ADMIN_COPILOT" : "FAN_CHAT")
                .availableTools(availableTools)
                .availableToolDescriptions(availableToolDescriptions)
                .metadata(metadata)
                .build();

        int inputTokens = 0;
        int outputTokens = 0;
        Long ttftMs = null;
        String usedModel = llmGateway.getActiveModelName() != null ? llmGateway.getActiveModelName() : properties.getModel();
        String usedProvider = llmGateway.getActiveProviderKey() != null ? llmGateway.getActiveProviderKey().toLowerCase() : properties.getProvider();
        String toolName = null;
        boolean toolSuccess = false;
        boolean fallbackUsed = false;
        Map<String, Object> toolResult = null;
        String candidateAnswer = null;

        try {
            LlmResponse plan = llmGateway.planAction(llmRequest);
            inputTokens += plan.getInputTokens();
            outputTokens += plan.getOutputTokens();
            ttftMs = plan.getTtftMs();
            if (plan.getModelName() != null) usedModel = plan.getModelName();
            if (plan.getProviderName() != null) usedProvider = plan.getProviderName();

            if (plan.hasToolCall()) {
                toolName = plan.getToolCallName();
                ToolExecutionContext toolContext = ToolExecutionContext.builder()
                        .traceId(traceId)
                        .userId(userId)
                        .adminPrivileges(adminPrivileges)
                        .build();

                toolResult = toolRegistry.validateAndExecute(toolName, plan.getToolArguments(), toolContext);
                toolSuccess = true;

                try {
                    LlmResponse grounded = llmGateway.composeGroundedAnswer(llmRequest, toolName, toolResult);
                    inputTokens += grounded.getInputTokens();
                    outputTokens += grounded.getOutputTokens();
                    candidateAnswer = grounded.getAnswerText();
                } catch (RuntimeException synthEx) {
                    log.warn("[AI][Fallback] Falha na síntese pós-tool '{}': {}", toolName, synthEx.getMessage());
                    fallbackUsed = true;
                    candidateAnswer = outputGuardrail.buildSafeFallback(toolName, toolResult);
                }
            } else {
                candidateAnswer = plan.getAnswerText();
            }
        } catch (ToolValidationException valEx) {
            log.warn("[AI][ToolValidation] Schema/Permissão inválido para tool '{}': {}", toolName, valEx.getMessage());
            toolSuccess = false;
            fallbackUsed = true;
            candidateAnswer = "Não foi possível executar a consulta solicitada devido a parâmetros inválidos.";
        } catch (AiProviderUnavailableException providerEx) {
            log.warn("[AI][Fallback] Provedor de IA indisponível ({}): {}", usedProvider, providerEx.getMessage());
            fallbackUsed = true;
            candidateAnswer = outputGuardrail.buildSafeFallback(toolName, toolResult);
        } catch (RuntimeException ex) {
            log.error("[AI][Error] Falha inesperada no orquestrador de IA: {}", ex.getMessage(), ex);
            fallbackUsed = true;
            candidateAnswer = outputGuardrail.buildSafeFallback(toolName, toolResult);
        }

        OutputGuardrailService.OutputValidation outCheck =
                outputGuardrail.validateAndGround(candidateAnswer, toolName, toolResult);
        if (outCheck.isFallbackApplied()) {
            fallbackUsed = true;
        }

        long latencyMs = elapsedMs(startNs);
        recordAndReturn(
                traceId, promptVersion, usedModel, usedProvider,
                latencyMs, ttftMs, inputTokens, outputTokens,
                toolName, toolSuccess, false, null,
                fallbackUsed, outCheck.getGroundednessScore()
        );

        return AiChatResponseDto.builder()
                .traceId(traceId)
                .answer(outCheck.getSafeAnswer())
                .toolUsed(toolName)
                .toolExecutionSuccess(toolSuccess)
                .guardrailBlocked(false)
                .fallbackUsed(fallbackUsed)
                .groundednessScore(outCheck.getGroundednessScore())
                .promptVersion(promptVersion)
                .modelName(usedModel)
                .latencyMs(latencyMs)
                .toolData(toolResult)
                .build();
    }

    private void recordAndReturn(
            String traceId,
            String promptVersion,
            String modelName,
            String provider,
            long latencyMs,
            Long ttftMs,
            int inputTokens,
            int outputTokens,
            String toolName,
            boolean toolExecutionSuccess,
            boolean guardrailBlocked,
            String guardrailReason,
            boolean fallbackUsed,
            BigDecimal groundednessScore
    ) {
        BigDecimal cost = (inputTokens == 0 && outputTokens == 0)
                ? BigDecimal.ZERO
                : llmGateway.estimateCostUsd(inputTokens, outputTokens, provider);
        AiExecutionMetric metric = AiExecutionMetric.builder()
                .traceId(traceId)
                .promptVersion(promptVersion)
                .modelName(modelName)
                .provider(provider)
                .latencyMs(latencyMs)
                .ttftMs(ttftMs)
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .totalTokens(inputTokens + outputTokens)
                .estimatedCostUsd(cost)
                .toolName(toolName)
                .toolExecutionSuccess(toolExecutionSuccess)
                .guardrailBlocked(guardrailBlocked)
                .guardrailReason(guardrailReason)
                .fallbackUsed(fallbackUsed)
                .groundednessScore(groundednessScore != null ? groundednessScore : BigDecimal.ZERO)
                .build();
        metricsService.recordMetric(metric);
    }

    private long elapsedMs(long startNs) {
        return Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
    }
}
