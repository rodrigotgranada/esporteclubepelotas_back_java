package com.esporteclubepelotas.api.modules.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "ai_pending_actions", indexes = {
        @Index(name = "idx_ai_pending_actions_status", columnList = "status, created_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiPendingAction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "action_type", nullable = false, length = 60)
    private String actionType;

    @Column(name = "target_match_id")
    private UUID targetMatchId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private AiPendingActionStatus status = AiPendingActionStatus.AGUARDANDO_APROVACAO;

    @Column(name = "proposed_title", nullable = false, length = 200)
    private String proposedTitle;

    @Column(name = "proposed_subtitle", length = 300)
    private String proposedSubtitle;

    @Column(name = "proposed_summary", length = 500)
    private String proposedSummary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposed_content", nullable = false)
    @Builder.Default
    private Map<String, Object> proposedContent = new HashMap<>();

    @Column(name = "category_id", length = 64)
    private String categoryId;

    @Column(name = "requested_by_user_id", length = 36)
    private String requestedByUserId;

    @Column(name = "reviewed_by_user_id", length = 36)
    private String reviewedByUserId;

    @Column(name = "created_news_article_id")
    private UUID createdNewsArticleId;

    @Column(name = "review_notes", length = 300)
    private String reviewNotes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;
}
