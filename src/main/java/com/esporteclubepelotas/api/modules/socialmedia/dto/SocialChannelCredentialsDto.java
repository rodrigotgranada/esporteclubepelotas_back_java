package com.esporteclubepelotas.api.modules.socialmedia.dto;

import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SocialChannelCredentialsDto {
    private String id;
    private SocialPlatform platform;
    private String displayName;
    private boolean enabled;
    private SocialPublishMode publishMode;
    private String accountHandle;
    private String bioLinkCta;
    private String appId;
    private boolean hasAppSecret;
    private String appSecretMasked;
    private String externalAccountId;
    private boolean hasAccessToken;
    private String accessTokenMasked;
    private boolean hasRefreshToken;
    private String refreshTokenMasked;
    private String apiVersion;
    private String redirectUri;
    private String defaultPrivacyLevel;
    private Instant tokenExpiresAt;
    private Instant lastValidatedAt;
    private boolean connected;
    private Instant updatedAt;
}
