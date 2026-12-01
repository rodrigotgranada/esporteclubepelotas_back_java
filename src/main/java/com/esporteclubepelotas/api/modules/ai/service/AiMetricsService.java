package com.esporteclubepelotas.api.modules.ai.service;

import com.esporteclubepelotas.api.modules.ai.dto.AiMetricsSummaryDto;
import com.esporteclubepelotas.api.modules.ai.entity.AiExecutionMetric;
import com.esporteclubepelotas.api.modules.ai.llm.LlmGatewayService;
import com.esporteclubepelotas.api.modules.ai.repository.AiExecutionMetricRepository;
import com.esporteclubepelotas.api.modules.setting.service.SettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AiMetricsService {

    private static final ZoneId CLUB_ZONE = ZoneId.of("America/Sao_Paulo");

    private final AiExecutionMetricRepository metricRepository;
    private final LlmGatewayService llmGatewayService;
    private final SettingService settingService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiExecutionMetric recordMetric(AiExecutionMetric metric) {
        return metricRepository.save(metric);
    }

    @Transactional(readOnly = true)
    public AiMetricsSummaryDto getSummary() {
        return getSummary(14);
    }

    @Transactional(readOnly = true)
    public AiMetricsSummaryDto getSummary(int days) {
        int clampedDays = Math.min(Math.max(days, 1), 60);
        boolean assistantEnabled = settingService.isAiAssistantEnabled();
        List<AiExecutionMetric> all = metricRepository.findAll();
        long total = all.size();

        String activeProvider = llmGatewayService.getActiveProviderKey();
        String activeModel = llmGatewayService.getActiveModelName();
        boolean geminiConfigured = llmGatewayService.isGeminiConfigured();
        boolean groqConfigured = llmGatewayService.isGroqConfigured();

        if (total == 0) {
            return AiMetricsSummaryDto.builder()
                    .assistantEnabled(assistantEnabled)
                    .activeProvider(activeProvider)
                    .activeModel(activeModel)
                    .geminiConfigured(geminiConfigured)
                    .groqConfigured(groqConfigured)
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
                    .dailySeries(buildEmptyDailySeries(clampedDays))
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

        Map<LocalDate, DailyAccumulator> dailyMap = initDailyMap(clampedDays);

        for (AiExecutionMetric m : all) {
            BigDecimal rowCost = m.getEstimatedCostUsd() != null ? m.getEstimatedCostUsd() : BigDecimal.ZERO;
            totalCost = totalCost.add(rowCost);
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

            Instant created = m.getCreatedAt() != null ? m.getCreatedAt() : Instant.now();
            LocalDate day = created.atZone(CLUB_ZONE).toLocalDate();
            DailyAccumulator acc = dailyMap.get(day);
            if (acc != null) {
                acc.executions++;
                acc.inputTokens += m.getInputTokens();
                acc.outputTokens += m.getOutputTokens();
                acc.totalTokens += m.getTotalTokens();
                acc.costUsd = acc.costUsd.add(rowCost);
            }
        }

        List<AiMetricsSummaryDto.DailyAiMetricDto> series = dailyMap.entrySet().stream()
                .map(entry -> AiMetricsSummaryDto.DailyAiMetricDto.builder()
                        .date(entry.getKey().toString())
                        .executions(entry.getValue().executions)
                        .inputTokens(entry.getValue().inputTokens)
                        .outputTokens(entry.getValue().outputTokens)
                        .totalTokens(entry.getValue().totalTokens)
                        .estimatedCostUsd(entry.getValue().costUsd.setScale(6, RoundingMode.HALF_UP))
                        .build())
                .toList();

        return AiMetricsSummaryDto.builder()
                .assistantEnabled(assistantEnabled)
                .activeProvider(activeProvider)
                .activeModel(activeModel)
                .geminiConfigured(geminiConfigured)
                .groqConfigured(groqConfigured)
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
                .dailySeries(series)
                .build();
    }

    private Map<LocalDate, DailyAccumulator> initDailyMap(int days) {
        LocalDate today = LocalDate.now(CLUB_ZONE);
        Map<LocalDate, DailyAccumulator> map = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) {
            map.put(today.minusDays(i), new DailyAccumulator());
        }
        return map;
    }

    private List<AiMetricsSummaryDto.DailyAiMetricDto> buildEmptyDailySeries(int days) {
        List<AiMetricsSummaryDto.DailyAiMetricDto> list = new ArrayList<>(days);
        for (LocalDate day : initDailyMap(days).keySet()) {
            list.add(AiMetricsSummaryDto.DailyAiMetricDto.builder()
                    .date(day.toString())
                    .executions(0)
                    .inputTokens(0)
                    .outputTokens(0)
                    .totalTokens(0)
                    .estimatedCostUsd(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP))
                    .build());
        }
        return list;
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static class DailyAccumulator {
        long executions = 0;
        long inputTokens = 0;
        long outputTokens = 0;
        long totalTokens = 0;
        BigDecimal costUsd = BigDecimal.ZERO;
    }
}
