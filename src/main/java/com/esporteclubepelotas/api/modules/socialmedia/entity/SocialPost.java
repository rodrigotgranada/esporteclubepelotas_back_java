package com.esporteclubepelotas.api.modules.socialmedia.entity;

import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlacement;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "social_posts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SocialPost {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "news_article_id", length = 36)
    private String newsArticleId;

    @Column(name = "news_title", length = 255)
    private String newsTitle;

    @Column(name = "article_url", columnDefinition = "TEXT")
    private String articleUrl;

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 20)
    @Builder.Default
    private SocialMediaType mediaType = SocialMediaType.IMAGE;

    @Enumerated(EnumType.STRING)
    @Column(name = "placement", nullable = false, length = 20)
    @Builder.Default
    private SocialPlacement placement = SocialPlacement.FEED;

    @Column(columnDefinition = "TEXT")
    private String caption;

    @Column(name = "created_by_user_id", length = 36)
    private String createdByUserId;

    @Column(name = "created_by_name", length = 120)
    private String createdByName;

    @OneToMany(mappedBy = "socialPost", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @BatchSize(size = 20)
    @OrderBy("platform ASC")
    @Builder.Default
    private List<SocialPostTarget> targets = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
