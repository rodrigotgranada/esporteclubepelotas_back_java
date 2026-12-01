package com.esporteclubepelotas.api.modules.ai.service;

import com.esporteclubepelotas.api.modules.ai.dto.AiMetricsSummaryDto;
import com.esporteclubepelotas.api.modules.ai.entity.AiExecutionMetric;
import com.esporteclubepelotas.api.modules.ai.llm.LlmGatewayService;
import com.esporteclubepelotas.api.modules.ai.repository.AiExecutionMetricRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AiMetricsService {

    private final AiExecutionMetricRepository metricRepository;
    private final LlmGatewayService llmGatewayService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiExecutionMetric recordMetric(AiExecutionMetric metric) {
        return metricRepository.save(metric);
    }

    @Transactional(readOnly = true)
    public AiMetricsSummaryDto getSummary() {
        List<AiExecutionMetric> all = metricRepository.findAll();
        long total = all.size();
        if (total == 0) {
            return AiMetricsSummaryDto.builder()
                    .totalExecutions(0)
                    .totalEstimatedCostUsd(BigDecimal.ZERO)
                    .averageLatencyMs(0.0)
                    .averageTtftMs(0.0)
                    .totalInputTokens(0)
                    .totalOutputTokens(0)
                    .totalTokens(0)
                    .toolSuccessRate(0.0)
                    .guardrailBlockRate(0.0)
                    .fallbackRate(0.0)
                    .averageGroundednessScore(0.0)
                    .circuitBreakerState(llmGatewayService.getCircuitBreakerState().name())
                    .build();
        }

        BigDecimal totalCost = BigDecimal.ZERO;
        long latencySum = 0;
        long ttftSum = 0;
        long ttftCount = 0;
        long inputSum = 0;
        long outputSum = 0;
        long toolInvocations = 0;
        long toolSuccessCount = 0;
        long guardrailBlockedCount = 0;
        long fallbackCount = 0;
        BigDecimal groundednessSum = BigDecimal.ZERO;

        for (AiExecutionMetric m : all) {
            totalCost = totalCost.add(m.getEstimatedCostUsd() != null ? m.getEstimatedCostUsd() : BigDecimal.ZERO);
            latencySum += m.getLatencyMs();
            if (m.getTtftMs() != null) {
                ttftSum += m.getTtftMs();
                ttftCount++;
            }
            inputSum += m.getInputTokens();
            outputSum += m.getOutputTokens();
            if (m.getToolName() != null && !m.getToolName().isBlank()) {
                toolInvocations++;
                if (m.isToolExecutionSuccess()) {
                    toolSuccessCount++;
                }
            }
            if (m.isGuardrailBlocked()) {
                guardrailBlockedCount++;
            }
            if (m.isFallbackUsed()) {
                fallbackCount++;
            }
            groundednessSum = groundednessSum.add(
                    m.getGroundednessScore() != null ? m.getGroundednessScore() : BigDecimal.ZERO
            );
        }

        return AiMetricsSummaryDto.builder()
                .totalExecutions(total)
                .totalEstimatedCostUsd(totalCost.setScale(6, RoundingMode.HALF_UP))
                .averageLatencyMs(round2((double) latencySum / total))
                .averageTtftMs(ttftCount > 0 ? round2((double) ttftSum / ttftCount) : 0.0)
                .totalInputTokens(inputSum)
                .totalOutputTokens(outputSum)
                .totalTokens(inputSum + outputSum)
                .toolSuccessRate(toolInvocations > 0 ? round2((double) toolSuccessCount / toolInvocations) : 1.0)
                .guardrailBlockRate(round2((double) guardrailBlockedCount / total))
                .fallbackRate(round2((double) fallbackCount / total))
                .averageGroundednessScore(groundednessSum
                        .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP)
                        .doubleValue())
                .circuitBreakerState(llmGatewayService.getCircuitBreakerState().name())
                .build();
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
