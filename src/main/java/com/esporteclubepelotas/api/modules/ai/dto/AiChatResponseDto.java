package com.esporteclubepelotas.api.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatResponseDto {
    private String traceId;
    private String answer;
    private String toolUsed;
    private boolean toolExecutionSuccess;
    private boolean guardrailBlocked;
    private String guardrailReason;
    private boolean fallbackUsed;
    private BigDecimal groundednessScore;
    private String promptVersion;
    private String modelName;
    private long latencyMs;
    private Map<String, Object> toolData;
}
