package com.esporteclubepelotas.api.modules.promotion.entity;

import com.esporteclubepelotas.api.modules.promotion.model.PromotionClickMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "promotions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Promotion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    private String imageUrl;

    @Column(name = "target_url", columnDefinition = "TEXT")
    private String targetUrl;

    @Column(name = "button_label", length = 80)
    private String buttonLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "click_mode", nullable = false, length = 20)
    @Builder.Default
    private PromotionClickMode clickMode = PromotionClickMode.BUTTON_ONLY;

    @Column(name = "show_button", nullable = false)
    @Builder.Default
    private boolean showButton = true;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = false;

    @Column(name = "is_deleted", nullable = false)
    @Builder.Default
    private boolean isDeleted = false;

    @Column(name = "created_by_id", length = 36)
    private String createdById;

    @Column(name = "updated_by_id", length = 36)
    private String updatedById;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
