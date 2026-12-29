package com.esporteclubepelotas.api.modules.socialmedia.dto;

import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSocialChannelCredentialsDto {
    private Boolean enabled;

    private SocialPublishMode publishMode;

    @Size(max = 80, message = "O nome de exibição deve ter no máximo 80 caracteres.")
    private String displayName;

    @Size(max = 120, message = "O identificador da conta deve ter no máximo 120 caracteres.")
    private String accountHandle;

    @Size(max = 255, message = "O texto de chamada/CTA deve ter no máximo 255 caracteres.")
    private String bioLinkCta;

    @Size(max = 160, message = "O App ID / Client Key deve ter no máximo 160 caracteres.")
    private String appId;

    @Size(max = 500, message = "O App Secret / Client Secret deve ter no máximo 500 caracteres.")
    private String appSecret;

    private Boolean clearAppSecret;

    @Size(max = 120, message = "O ID da página ou conta externa deve ter no máximo 120 caracteres.")
    private String externalAccountId;

    @Size(max = 2000, message = "O Access Token deve ter no máximo 2000 caracteres.")
    private String accessToken;

    private Boolean clearAccessToken;

    @Size(max = 2000, message = "O Refresh Token deve ter no máximo 2000 caracteres.")
    private String refreshToken;

    private Boolean clearRefreshToken;

    @Size(max = 30, message = "A versão da API deve ter no máximo 30 caracteres.")
    private String apiVersion;

    @Size(max = 500, message = "A URI de redirecionamento deve ter no máximo 500 caracteres.")
    private String redirectUri;

    @Size(max = 40, message = "O nível de privacidade deve ter no máximo 40 caracteres.")
    private String defaultPrivacyLevel;

    private Instant tokenExpiresAt;
}
