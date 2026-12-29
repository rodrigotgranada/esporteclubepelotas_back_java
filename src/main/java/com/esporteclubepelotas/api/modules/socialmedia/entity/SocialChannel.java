package com.esporteclubepelotas.api.modules.socialmedia.entity;

import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "social_channels")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SocialChannel {

    @Id
    @Column(length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true, length = 30)
    private SocialPlatform platform;

    @Column(name = "display_name", nullable = false, length = 80)
    private String displayName;

    @Column(name = "is_enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "publish_mode", nullable = false, length = 30)
    @Builder.Default
    private SocialPublishMode publishMode = SocialPublishMode.PREVIEW;

    @Column(name = "account_handle", length = 120)
    private String accountHandle;

    @Column(name = "external_account_id", length = 120)
    private String externalAccountId;

    @Column(name = "app_id", length = 160)
    private String appId;

    @Column(name = "encrypted_app_secret", columnDefinition = "TEXT")
    private String encryptedAppSecret;

    @Column(name = "api_version", length = 30)
    private String apiVersion;

    @Column(name = "redirect_uri", length = 500)
    private String redirectUri;

    @Column(name = "default_privacy_level", length = 40)
    private String defaultPrivacyLevel;

    @Column(name = "encrypted_access_token", columnDefinition = "TEXT")
    private String encryptedAccessToken;

    @Column(name = "encrypted_refresh_token", columnDefinition = "TEXT")
    private String encryptedRefreshToken;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(name = "last_validated_at")
    private Instant lastValidatedAt;

    @Column(name = "bio_link_cta", length = 255)
    private String bioLinkCta;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
