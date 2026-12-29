package com.esporteclubepelotas.api.modules.socialmedia.entity;

import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "social_post_targets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SocialPostTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "social_post_id", nullable = false)
    private SocialPost socialPost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SocialPlatform platform;

    @Column(name = "channel_enabled_snapshot", nullable = false)
    @Builder.Default
    private boolean channelEnabledSnapshot = true;

    @Column(name = "custom_caption", nullable = false, columnDefinition = "TEXT")
    private String customCaption;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_status", nullable = false, length = 30)
    @Builder.Default
    private SocialTargetStatus targetStatus = SocialTargetStatus.SIMULATED;

    @Column(name = "external_post_id", length = 160)
    private String externalPostId;

    @Column(name = "external_post_url", columnDefinition = "TEXT")
    private String externalPostUrl;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "published_at")
    private Instant publishedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
