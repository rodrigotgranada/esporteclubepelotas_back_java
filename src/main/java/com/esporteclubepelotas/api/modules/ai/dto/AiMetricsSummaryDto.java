package com.esporteclubepelotas.api.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiMetricsSummaryDto {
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
}
