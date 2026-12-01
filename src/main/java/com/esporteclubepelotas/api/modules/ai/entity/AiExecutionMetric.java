package com.esporteclubepelotas.api.modules.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_execution_metrics", indexes = {
        @Index(name = "idx_ai_metrics_created_at", columnList = "created_at"),
        @Index(name = "idx_ai_metrics_trace_id", columnList = "trace_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiExecutionMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "prompt_version", nullable = false, length = 40)
    private String promptVersion;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(name = "latency_ms", nullable = false)
    @Builder.Default
    private long latencyMs = 0L;

    @Column(name = "ttft_ms")
    private Long ttftMs;

    @Column(name = "input_tokens", nullable = false)
    @Builder.Default
    private int inputTokens = 0;

    @Column(name = "output_tokens", nullable = false)
    @Builder.Default
    private int outputTokens = 0;

    @Column(name = "total_tokens", nullable = false)
    @Builder.Default
    private int totalTokens = 0;

    @Column(name = "estimated_cost_usd", nullable = false, precision = 12, scale = 6)
    @Builder.Default
    private BigDecimal estimatedCostUsd = BigDecimal.ZERO;

    @Column(name = "tool_name", length = 80)
    private String toolName;

    @Column(name = "tool_execution_success", nullable = false)
    @Builder.Default
    private boolean toolExecutionSuccess = false;

    @Column(name = "guardrail_blocked", nullable = false)
    @Builder.Default
    private boolean guardrailBlocked = false;

    @Column(name = "guardrail_reason", length = 255)
    private String guardrailReason;

    @Column(name = "fallback_used", nullable = false)
    @Builder.Default
    private boolean fallbackUsed = false;

    @Column(name = "groundedness_score", nullable = false, precision = 4, scale = 2)
    @Builder.Default
    private BigDecimal groundednessScore = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
