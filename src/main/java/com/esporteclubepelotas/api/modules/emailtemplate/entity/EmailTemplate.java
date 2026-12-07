package com.esporteclubepelotas.api.modules.emailtemplate.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "email_templates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "template_key", nullable = false, unique = true, length = 60)
    private String templateKey;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 400)
    private String description;

    @Column(nullable = false, length = 255)
    private String subject;

    @Column(length = 255)
    private String preheader;

    @Column(name = "header_bg_color", nullable = false, length = 7)
    @Builder.Default
    private String headerBgColor = "#0f2d59";

    @Column(name = "accent_color", nullable = false, length = 7)
    @Builder.Default
    private String accentColor = "#fbc02d";

    @Column(name = "header_title", nullable = false, length = 160)
    @Builder.Default
    private String headerTitle = "Esporte Clube Pelotas";

    @Column(name = "header_subtitle", length = 160)
    private String headerSubtitle;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Column(name = "banner_url", length = 500)
    private String bannerUrl;

    @Column(nullable = false, length = 200)
    private String heading;

    @Column(name = "body_html", nullable = false, columnDefinition = "TEXT")
    private String bodyHtml;

    @Column(name = "cta_label", length = 80)
    private String ctaLabel;

    @Column(name = "cta_url_placeholder", length = 160)
    private String ctaUrlPlaceholder;

    @Column(name = "footer_text", length = 500)
    private String footerText;

    @Column(name = "available_variables", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String availableVariables = "[]";

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
