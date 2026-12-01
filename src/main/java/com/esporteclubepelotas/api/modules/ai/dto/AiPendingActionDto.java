package com.esporteclubepelotas.api.modules.ai.dto;

import com.esporteclubepelotas.api.modules.ai.entity.AiPendingAction;
import com.esporteclubepelotas.api.modules.ai.entity.AiPendingActionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiPendingActionDto {
    private UUID id;
    private String traceId;
    private String actionType;
    private UUID targetMatchId;
    private AiPendingActionStatus status;
    private String proposedTitle;
    private String proposedSubtitle;
    private String proposedSummary;
    private Map<String, Object> proposedContent;
    private String categoryId;
    private String requestedByUserId;
    private String reviewedByUserId;
    private UUID createdNewsArticleId;
    private String reviewNotes;
    private Instant createdAt;
    private Instant reviewedAt;

    public static AiPendingActionDto fromEntity(AiPendingAction entity) {
        return AiPendingActionDto.builder()
                .id(entity.getId())
                .traceId(entity.getTraceId())
                .actionType(entity.getActionType())
                .targetMatchId(entity.getTargetMatchId())
                .status(entity.getStatus())
                .proposedTitle(entity.getProposedTitle())
                .proposedSubtitle(entity.getProposedSubtitle())
                .proposedSummary(entity.getProposedSummary())
                .proposedContent(entity.getProposedContent())
                .categoryId(entity.getCategoryId())
                .requestedByUserId(entity.getRequestedByUserId())
                .reviewedByUserId(entity.getReviewedByUserId())
                .createdNewsArticleId(entity.getCreatedNewsArticleId())
                .reviewNotes(entity.getReviewNotes())
                .createdAt(entity.getCreatedAt())
                .reviewedAt(entity.getReviewedAt())
                .build();
    }
}
