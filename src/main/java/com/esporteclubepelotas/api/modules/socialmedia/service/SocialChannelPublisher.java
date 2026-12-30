package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.security.SecretCryptoService;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlacement;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Orquestra o disparo por canal social.
 * - Modo PREVIEW: simula e registra o histórico completo sem chamadas externas.
 * - Modo LIVE (Meta Facebook & Instagram): publica imagens e vídeos diretamente
 *   via Meta Graph API usando as credenciais criptografadas cadastradas no Gestão.
 */
@Slf4j
@Component
public class SocialChannelPublisher {

    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(20);
    private static final int IG_MAX_POLL_ATTEMPTS = 12;
    private static final long IG_POLL_INTERVAL_MS = 2000L;

    private final SecretCryptoService cryptoService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String publicApiBaseUrl;
    private final String frontendBaseUrl;
    private final long pollIntervalMs;

    @Autowired
    public SocialChannelPublisher(
            SecretCryptoService cryptoService,
            ObjectMapper objectMapper,
            @Value("${app.storage.local.public-base-url:${APP_PUBLIC_URL:}}") String publicApiBaseUrl,
            @Value("${frontend.url:}") String frontendBaseUrl
    ) {
        this(
                cryptoService,
                objectMapper,
                HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build(),
                publicApiBaseUrl,
                frontendBaseUrl,
                IG_POLL_INTERVAL_MS
        );
    }

    SocialChannelPublisher(
            SecretCryptoService cryptoService,
            ObjectMapper objectMapper,
            HttpClient httpClient,
            String publicApiBaseUrl,
            String frontendBaseUrl,
            long pollIntervalMs
    ) {
        this.cryptoService = cryptoService;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.publicApiBaseUrl = publicApiBaseUrl != null ? publicApiBaseUrl.trim() : "";
        this.frontendBaseUrl = frontendBaseUrl != null ? frontendBaseUrl.trim() : "";
        this.pollIntervalMs = pollIntervalMs;
    }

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

        if (cleanArticleUrl.isBlank() || cta.isBlank()) {
            return trimmedBase;
        }
        String normalizedBase = trimmedBase.toLowerCase(Locale.ROOT);
        if (normalizedBase.contains(cta.toLowerCase(Locale.ROOT))) {
            return trimmedBase;
        }
        return trimmedBase + "\n\n" + cta;
    }

    public PublishExecutionResult execute(SocialChannel channel, SocialPost post, String finalCaption) {
        if (channel.getPublishMode() == SocialPublishMode.PREVIEW) {
            return new PublishExecutionResult(
                    SocialTargetStatus.SIMULATED,
                    "preview-" + channel.getPlatform().name().toLowerCase(Locale.ROOT) + "-" + post.getId(),
                    null,
                    null,
                    Instant.now()
            );
        }

        String accessToken = cryptoService.decryptOrNull(channel.getEncryptedAccessToken());
        if (accessToken == null || accessToken.isBlank()) {
            return failedResult("Access Token não configurado para " + channel.getDisplayName() + ".");
        }

        if (channel.getPlatform() == SocialPlatform.TIKTOK) {
            return new PublishExecutionResult(
                    SocialTargetStatus.READY,
                    null,
                    null,
                    "Publicação real do TikTok ainda não ativada (configure e habilite após Sandbox/Auditoria).",
                    null
            );
        }

        if (channel.getExternalAccountId() == null || channel.getExternalAccountId().isBlank()) {
            return failedResult("ID da conta/página externa não configurado para " + channel.getDisplayName() + ".");
        }

        String publicMediaUrl = resolvePublicMediaUrl(post.getImageUrl());
        if (!publicMediaUrl.startsWith("http://") && !publicMediaUrl.startsWith("https://")) {
            return failedResult("A URL pública da mídia é inválida para a Meta Graph API: " + publicMediaUrl);
        }

        boolean isVideo = post.getMediaType() == SocialMediaType.VIDEO;
        boolean isStory = post.getPlacement() == SocialPlacement.STORY;
        String version = resolveGraphVersion(channel);

        if (channel.getPlatform() == SocialPlatform.FACEBOOK) {
            if (isStory) {
                return publishFacebookStory(channel.getExternalAccountId().trim(), accessToken.trim(), version,
                        publicMediaUrl, isVideo);
            }
            return publishToFacebook(channel.getExternalAccountId().trim(), accessToken.trim(), version,
                    publicMediaUrl, finalCaption, isVideo);
        }
        return publishToInstagram(channel.getExternalAccountId().trim(), accessToken.trim(), version,
                publicMediaUrl, finalCaption, isVideo, isStory);
    }

    String resolvePublicMediaUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "";
        }
        String trimmed = rawUrl.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String base = trimmed.startsWith("/uploads/")
                ? (!publicApiBaseUrl.isBlank() ? publicApiBaseUrl : frontendBaseUrl)
                : (!frontendBaseUrl.isBlank() ? frontendBaseUrl : publicApiBaseUrl);
        if (base.isBlank()) {
            return trimmed;
        }
        String cleanBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String cleanPath = trimmed.startsWith("/") ? trimmed : "/" + trimmed;
        return cleanBase + cleanPath;
    }

    private PublishExecutionResult publishToFacebook(
            String pageId,
            String accessToken,
            String version,
            String mediaUrl,
            String caption,
            boolean isVideo
    ) {
        String encodedPageId = URLEncoder.encode(pageId, StandardCharsets.UTF_8);
        String endpoint = isVideo
                ? "https://graph.facebook.com/" + version + "/" + encodedPageId + "/videos"
                : "https://graph.facebook.com/" + version + "/" + encodedPageId + "/photos";

        Map<String, String> params = new LinkedHashMap<>();
        params.put("published", "true");
        if (isVideo) {
            params.put("file_url", mediaUrl);
            params.put("description", caption);
        } else {
            params.put("url", mediaUrl);
            params.put("message", caption);
        }

        try {
            HttpResponse<String> res = sendFormPost(endpoint, accessToken, params);
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                return failedResult("Meta Facebook recusou a publicação (" + extractMetaError(res.body(), res.statusCode()) + ").");
            }
            JsonNode root = objectMapper.readTree(res.body());
            String postId = root.hasNonNull("post_id")
                    ? root.get("post_id").asText()
                    : root.path("id").asText(null);
            String fallbackUrl = postId != null
                    ? (isVideo
                        ? "https://www.facebook.com/" + encodedPageId + "/videos/" + postId
                        : "https://www.facebook.com/" + postId)
                    : null;
            String externalUrl = postId != null
                    ? fetchFacebookPermalink(postId, accessToken, version, fallbackUrl)
                    : null;
            return new PublishExecutionResult(
                    SocialTargetStatus.PUBLISHED,
                    postId,
                    externalUrl,
                    null,
                    Instant.now()
            );
        } catch (Exception ex) {
            log.error("Erro ao publicar no Facebook (Page {}): {}", pageId, ex.getMessage(), ex);
            return failedResult("Falha de comunicação ao publicar no Facebook: " + ex.getMessage());
        }
    }

    private PublishExecutionResult publishFacebookStory(
            String pageId,
            String accessToken,
            String version,
            String mediaUrl,
            boolean isVideo
    ) {
        String encodedPageId = URLEncoder.encode(pageId, StandardCharsets.UTF_8);
        try {
            if (!isVideo) {
                // Etapa 1: Upload da foto como não publicada (published=false)
                String photoEndpoint = "https://graph.facebook.com/" + version + "/" + encodedPageId + "/photos";
                Map<String, String> photoParams = new LinkedHashMap<>();
                photoParams.put("url", mediaUrl);
                photoParams.put("published", "false");
                HttpResponse<String> photoRes = sendFormPost(photoEndpoint, accessToken, photoParams);
                if (photoRes.statusCode() < 200 || photoRes.statusCode() >= 300) {
                    return failedResult("Meta Facebook recusou a imagem do Story (" + extractMetaError(photoRes.body(), photoRes.statusCode()) + ").");
                }
                String photoId = objectMapper.readTree(photoRes.body()).path("id").asText(null);
                if (photoId == null || photoId.isBlank()) {
                    return failedResult("Meta Facebook não retornou o ID da imagem para o Story.");
                }

                // Etapa 2: Publicar em photo_stories
                String storyEndpoint = "https://graph.facebook.com/" + version + "/" + encodedPageId + "/photo_stories";
                HttpResponse<String> storyRes = sendFormPost(storyEndpoint, accessToken, Map.of("photo_id", photoId));
                if (storyRes.statusCode() < 200 || storyRes.statusCode() >= 300) {
                    return failedResult("Meta Facebook recusou o Story (" + extractMetaError(storyRes.body(), storyRes.statusCode()) + ").");
                }
                String postId = objectMapper.readTree(storyRes.body()).path("post_id").asText(photoId);
                return new PublishExecutionResult(
                        SocialTargetStatus.PUBLISHED,
                        postId,
                        "https://www.facebook.com/stories/" + encodedPageId,
                        null,
                        Instant.now()
                );
            }

            // Vídeo Story em 3 fases (start -> rupload file_url -> finish)
            String videoStoriesEndpoint = "https://graph.facebook.com/" + version + "/" + encodedPageId + "/video_stories";
            HttpResponse<String> startRes = sendFormPost(videoStoriesEndpoint, accessToken, Map.of("upload_phase", "start"));
            if (startRes.statusCode() < 200 || startRes.statusCode() >= 300) {
                return failedResult("Falha ao iniciar upload de Story de vídeo no Facebook (" + extractMetaError(startRes.body(), startRes.statusCode()) + ").");
            }
            JsonNode startJson = objectMapper.readTree(startRes.body());
            String videoId = startJson.path("video_id").asText(null);
            String uploadUrl = startJson.path("upload_url").asText(null);
            if (videoId == null || uploadUrl == null || uploadUrl.isBlank()) {
                return failedResult("Meta Facebook não retornou upload_url para o Story de vídeo.");
            }

            HttpRequest uploadReq = HttpRequest.newBuilder()
                    .uri(URI.create(uploadUrl))
                    .timeout(HTTP_TIMEOUT)
                    .header("Authorization", "OAuth " + accessToken)
                    .header("file_url", mediaUrl)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<String> transferRes = httpClient.send(uploadReq, HttpResponse.BodyHandlers.ofString());
            if (transferRes.statusCode() < 200 || transferRes.statusCode() >= 300) {
                return failedResult("Falha ao transferir vídeo para o Story do Facebook (" + extractMetaError(transferRes.body(), transferRes.statusCode()) + ").");
            }

            Map<String, String> finishParams = new LinkedHashMap<>();
            finishParams.put("upload_phase", "finish");
            finishParams.put("video_id", videoId);
            HttpResponse<String> finishRes = sendFormPost(videoStoriesEndpoint, accessToken, finishParams);
            if (finishRes.statusCode() < 200 || finishRes.statusCode() >= 300) {
                return failedResult("Falha ao finalizar Story de vídeo no Facebook (" + extractMetaError(finishRes.body(), finishRes.statusCode()) + ").");
            }
            String postId = objectMapper.readTree(finishRes.body()).path("post_id").asText(videoId);
            return new PublishExecutionResult(
                    SocialTargetStatus.PUBLISHED,
                    postId,
                    "https://www.facebook.com/stories/" + encodedPageId,
                    null,
                    Instant.now()
            );
        } catch (Exception ex) {
            log.error("Erro ao publicar Story no Facebook (Page {}): {}", pageId, ex.getMessage(), ex);
            return failedResult("Falha de comunicação ao publicar Story no Facebook: " + ex.getMessage());
        }
    }

    private PublishExecutionResult publishToInstagram(
            String igUserId,
            String accessToken,
            String version,
            String mediaUrl,
            String caption,
            boolean isVideo,
            boolean isStory
    ) {
        String encodedIgId = URLEncoder.encode(igUserId, StandardCharsets.UTF_8);
        String mediaEndpoint = "https://graph.facebook.com/" + version + "/" + encodedIgId + "/media";
        String publishEndpoint = "https://graph.facebook.com/" + version + "/" + encodedIgId + "/media_publish";

        Map<String, String> containerParams = new LinkedHashMap<>();
        if (isStory) {
            containerParams.put("media_type", "STORIES");
            if (isVideo) {
                containerParams.put("video_url", mediaUrl);
            } else {
                containerParams.put("image_url", mediaUrl);
            }
        } else {
            containerParams.put("caption", caption);
            if (isVideo) {
                containerParams.put("media_type", "REELS");
                containerParams.put("video_url", mediaUrl);
            } else {
                containerParams.put("image_url", mediaUrl);
            }
        }

        try {
            // Etapa 1: Criar container de mídia
            HttpResponse<String> containerRes = sendFormPost(mediaEndpoint, accessToken, containerParams);
            if (containerRes.statusCode() < 200 || containerRes.statusCode() >= 300) {
                return failedResult("Meta Instagram recusou a mídia (" + extractMetaError(containerRes.body(), containerRes.statusCode()) + ").");
            }
            String creationId = objectMapper.readTree(containerRes.body()).path("id").asText(null);
            if (creationId == null || creationId.isBlank()) {
                return failedResult("Meta Instagram não retornou o ID do container de mídia.");
            }

            // Etapa 2: Aguardar processamento do container (obrigatório em Reels e seguro em imagens)
            String statusError = waitForInstagramContainerReady(creationId, accessToken, version, isVideo);
            if (statusError != null) {
                return failedResult(statusError);
            }

            // Etapa 3: Publicar container no feed/Reels
            Map<String, String> publishParams = Map.of("creation_id", creationId);
            HttpResponse<String> publishRes = sendFormPost(publishEndpoint, accessToken, publishParams);
            if (publishRes.statusCode() < 200 || publishRes.statusCode() >= 300) {
                return failedResult("Falha ao finalizar publicação no Instagram (" + extractMetaError(publishRes.body(), publishRes.statusCode()) + ").");
            }
            String mediaId = objectMapper.readTree(publishRes.body()).path("id").asText(creationId);
            String permalink = fetchInstagramPermalink(mediaId, accessToken, version);

            return new PublishExecutionResult(
                    SocialTargetStatus.PUBLISHED,
                    mediaId,
                    permalink,
                    null,
                    Instant.now()
            );
        } catch (Exception ex) {
            log.error("Erro ao publicar no Instagram ({}): {}", igUserId, ex.getMessage(), ex);
            return failedResult("Falha de comunicação ao publicar no Instagram: " + ex.getMessage());
        }
    }

    private String waitForInstagramContainerReady(
            String creationId,
            String accessToken,
            String version,
            boolean isVideo
    ) throws Exception {
        String encodedId = URLEncoder.encode(creationId, StandardCharsets.UTF_8);
        String statusUrl = "https://graph.facebook.com/" + version + "/" + encodedId + "?fields=status_code,status";
        int maxAttempts = isVideo ? IG_MAX_POLL_ATTEMPTS : 4;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(statusUrl))
                    .timeout(HTTP_TIMEOUT)
                    .header("Authorization", "Bearer " + accessToken)
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(res.body());
                String code = root.path("status_code").asText("FINISHED");
                if ("FINISHED".equalsIgnoreCase(code) || "PUBLISHED".equalsIgnoreCase(code)) {
                    return null;
                }
                if ("ERROR".equalsIgnoreCase(code) || "EXPIRED".equalsIgnoreCase(code)) {
                    String detail = root.path("status").asText(code);
                    return "Meta Instagram falhou ao processar a mídia: " + detail;
                }
            }
            if (attempt < maxAttempts && pollIntervalMs > 0) {
                Thread.sleep(pollIntervalMs);
            }
        }

        return isVideo
                ? "O processamento do Reels na Meta excedeu o tempo limite. Tente um vídeo menor ou em MP4 H.264."
                : null;
    }

    private String fetchFacebookPermalink(
            String postId,
            String accessToken,
            String version,
            String fallbackUrl
    ) {
        try {
            String encodedId = URLEncoder.encode(postId, StandardCharsets.UTF_8);
            String url = "https://graph.facebook.com/" + version + "/" + encodedId + "?fields=permalink_url";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + accessToken)
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(res.body());
                if (root.hasNonNull("permalink_url")) {
                    return root.get("permalink_url").asText();
                }
            }
        } catch (Exception ignored) {
            // fallback para URL padrão construída
        }
        return fallbackUrl;
    }

    private String fetchInstagramPermalink(String mediaId, String accessToken, String version) {
        try {
            String encodedId = URLEncoder.encode(mediaId, StandardCharsets.UTF_8);
            String url = "https://graph.facebook.com/" + version + "/" + encodedId + "?fields=permalink";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + accessToken)
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(res.body());
                if (root.hasNonNull("permalink")) {
                    return root.get("permalink").asText();
                }
            }
        } catch (Exception ignored) {
            // Melhor esforço: caso falhe, mantemos mediaId sem bloquear publicação concluída
        }
        return null;
    }

    private HttpResponse<String> sendFormPost(
            String url,
            String accessToken,
            Map<String, String> params
    ) throws Exception {
        String formBody = params.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue() != null ? e.getValue() : "", StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(HTTP_TIMEOUT)
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                .build();
        return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String resolveGraphVersion(SocialChannel channel) {
        return channel.getApiVersion() != null && !channel.getApiVersion().isBlank()
                ? channel.getApiVersion().trim()
                : "v21.0";
    }

    private PublishExecutionResult failedResult(String message) {
        return new PublishExecutionResult(
                SocialTargetStatus.FAILED,
                null,
                null,
                message,
                null
        );
    }

    private String extractMetaError(String body, int statusCode) {
        try {
            JsonNode err = objectMapper.readTree(body).path("error");
            if (err.hasNonNull("message")) {
                return "HTTP " + statusCode + ": " + err.get("message").asText();
            }
        } catch (Exception ignored) {
            // fallback para status HTTP
        }
        return "HTTP " + statusCode;
    }
}
