package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;

/**
 * Orquestra o disparo por canal social. Enquanto o canal está em modo PREVIEW
 * (aguardando credenciais Meta / TikTok do clube), gera o registro completo
 * sem efetuar chamadas externas às APIs das redes.
 */
@Component
public class SocialChannelPublisher {

    public record PublishExecutionResult(
            SocialTargetStatus status,
            String externalPostId,
            String externalPostUrl,
            String errorMessage,
            Instant publishedAt
    ) {}

    public String buildPlatformCaption(
            SocialChannel channel,
            String baseCaption,
            String articleUrl,
            String explicitCustomCaption
    ) {
        if (explicitCustomCaption != null && !explicitCustomCaption.isBlank()) {
            return explicitCustomCaption.trim();
        }

        String trimmedBase = baseCaption != null ? baseCaption.trim() : "";
        String cleanArticleUrl = articleUrl != null ? articleUrl.trim() : "";
        String cta = channel.getBioLinkCta() != null && !channel.getBioLinkCta().isBlank()
                ? channel.getBioLinkCta().trim()
                : "";

        if (channel.getPlatform() == SocialPlatform.FACEBOOK) {
            if (!cleanArticleUrl.isBlank() && !trimmedBase.contains(cleanArticleUrl)) {
                return cta.isBlank()
                        ? trimmedBase + "\n\n" + cleanArticleUrl
                        : trimmedBase + "\n\n" + cta + "\n" + cleanArticleUrl;
            }
            return trimmedBase;
        }

        if (cta.isBlank()) {
            return trimmedBase;
        }
        String normalizedBase = trimmedBase.toLowerCase(Locale.ROOT);
        if (normalizedBase.contains(cta.toLowerCase(Locale.ROOT))) {
            return trimmedBase;
        }
        return trimmedBase + "\n\n" + cta;
    }

    public PublishExecutionResult execute(SocialChannel channel, SocialPost post, String finalCaption) {
        if (channel.getPublishMode() == SocialPublishMode.PREVIEW
                || channel.getEncryptedAccessToken() == null
                || channel.getEncryptedAccessToken().isBlank()) {
            return new PublishExecutionResult(
                    SocialTargetStatus.SIMULATED,
                    "preview-" + channel.getPlatform().name().toLowerCase(Locale.ROOT) + "-" + post.getId(),
                    null,
                    null,
                    Instant.now()
            );
        }

        return new PublishExecutionResult(
                SocialTargetStatus.READY,
                null,
                null,
                "Integração OAuth externa ainda aguardando aprovação do aplicativo.",
                null
        );
    }
}
