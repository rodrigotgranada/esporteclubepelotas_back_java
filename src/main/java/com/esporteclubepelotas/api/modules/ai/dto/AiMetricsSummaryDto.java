package com.esporteclubepelotas.api.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiMetricsSummaryDto {
    private boolean assistantEnabled;
    private String activeProvider;
    private String activeModel;
    private boolean geminiConfigured;
    private boolean groqConfigured;
    private long totalExecutions;
    private BigDecimal totalEstimatedCostUsd;
    private double averageLatencyMs;
    private double averageTtftMs;
    private long totalInputTokens;
    private long totalOutputTokens;
    private long totalTokens;
    private double toolSuccessRate;
    private double guardrailBlockRate;
    private double fallbackRate;
    private double averageGroundednessScore;
    private String circuitBreakerState;
    private List<DailyAiMetricDto> dailySeries;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyAiMetricDto {
        private String date;
        private long executions;
        private long inputTokens;
        private long outputTokens;
        private long totalTokens;
        private BigDecimal estimatedCostUsd;
    }
}
