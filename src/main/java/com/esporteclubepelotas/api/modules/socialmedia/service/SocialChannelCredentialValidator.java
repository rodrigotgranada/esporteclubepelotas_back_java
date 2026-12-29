package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.security.SecretCryptoService;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialCredentialValidationDto;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Valida integridade, descriptografia e conectividade opcional das credenciais
 * configuradas para Meta (Facebook / Instagram) e TikTok.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SocialChannelCredentialValidator {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final SecretCryptoService cryptoService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .build();

    public List<String> findMissingRequiredFields(SocialChannel channel) {
        List<String> missing = new ArrayList<>();
        if (channel.getAppId() == null || channel.getAppId().isBlank()) {
            missing.add(channel.getPlatform() == SocialPlatform.TIKTOK ? "Client Key" : "App ID");
        }
        String appSecret = cryptoService.decryptOrNull(channel.getEncryptedAppSecret());
        if (appSecret == null || appSecret.isBlank()) {
            missing.add(channel.getPlatform() == SocialPlatform.TIKTOK ? "Client Secret" : "App Secret");
        }
        if ((channel.getPlatform() == SocialPlatform.FACEBOOK || channel.getPlatform() == SocialPlatform.INSTAGRAM)
                && (channel.getExternalAccountId() == null || channel.getExternalAccountId().isBlank())) {
            missing.add(channel.getPlatform() == SocialPlatform.FACEBOOK ? "Page ID" : "IG Business Account ID");
        }
        String accessToken = cryptoService.decryptOrNull(channel.getEncryptedAccessToken());
        if (accessToken == null || accessToken.isBlank()) {
            missing.add("Access Token");
        }
        return missing;
    }

    public SocialCredentialValidationDto validate(SocialChannel channel) {
        List<String> missing = findMissingRequiredFields(channel);
        if (!missing.isEmpty()) {
            return SocialCredentialValidationDto.builder()
                    .valid(false)
                    .platform(channel.getPlatform())
                    .publishMode(channel.getPublishMode())
                    .remoteChecked(false)
                    .message("Campos obrigatórios pendentes para ativação: " + String.join(", ", missing) + ".")
                    .validatedAt(Instant.now())
                    .build();
        }

        String accessToken = cryptoService.decryptOrNull(channel.getEncryptedAccessToken());
        if (channel.getPlatform() == SocialPlatform.FACEBOOK || channel.getPlatform() == SocialPlatform.INSTAGRAM) {
            return validateMetaGraph(channel, accessToken);
        }
        return validateTikTok(channel, accessToken);
    }

    private SocialCredentialValidationDto validateMetaGraph(SocialChannel channel, String accessToken) {
        String version = channel.getApiVersion() != null && !channel.getApiVersion().isBlank()
                ? channel.getApiVersion().trim()
                : "v21.0";
        String accountId = URLEncoder.encode(channel.getExternalAccountId().trim(), StandardCharsets.UTF_8);
        String fields = channel.getPlatform() == SocialPlatform.INSTAGRAM ? "id,username" : "id,name";
        String url = "https://graph.facebook.com/" + version + "/" + accountId + "?fields=" + fields;

        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + accessToken.trim())
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(res.body());
                String label = root.hasNonNull("name")
                        ? root.get("name").asText()
                        : (root.hasNonNull("username") ? "@" + root.get("username").asText() : channel.getExternalAccountId());
                return SocialCredentialValidationDto.builder()
                        .valid(true)
                        .platform(channel.getPlatform())
                        .publishMode(channel.getPublishMode())
                        .remoteChecked(true)
                        .accountLabel(label)
                        .message("Conexão validada na Meta Graph API (" + version + ") para " + label + ".")
                        .validatedAt(Instant.now())
                        .build();
            }

            String apiError = extractMetaError(res.body(), res.statusCode());
            return SocialCredentialValidationDto.builder()
                    .valid(false)
                    .platform(channel.getPlatform())
                    .publishMode(channel.getPublishMode())
                    .remoteChecked(true)
                    .message("A Meta recusou as credenciais (" + apiError + "). Confira o Token e o ID da conta.")
                    .validatedAt(Instant.now())
                    .build();
        } catch (Exception ex) {
            log.warn("Falha ao consultar Meta Graph API na validação de {}: {}", channel.getPlatform(), ex.getMessage());
            return SocialCredentialValidationDto.builder()
                    .valid(false)
                    .platform(channel.getPlatform())
                    .publishMode(channel.getPublishMode())
                    .remoteChecked(true)
                    .message("Não foi possível contatar a Meta Graph API agora: " + ex.getMessage())
                    .validatedAt(Instant.now())
                    .build();
        }
    }

    private SocialCredentialValidationDto validateTikTok(SocialChannel channel, String accessToken) {
        String version = channel.getApiVersion() != null && !channel.getApiVersion().isBlank()
                ? channel.getApiVersion().trim()
                : "v2";
        String url = "https://open.tiktokapis.com/" + version + "/user/info/?fields=open_id,display_name";

        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + accessToken.trim())
                    .GET()
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(res.body());
                JsonNode userNode = root.path("data").path("user");
                String label = userNode.hasNonNull("display_name")
                        ? userNode.get("display_name").asText()
                        : channel.getAccountHandle();
                return SocialCredentialValidationDto.builder()
                        .valid(true)
                        .platform(channel.getPlatform())
                        .publishMode(channel.getPublishMode())
                        .remoteChecked(true)
                        .accountLabel(label)
                        .message("Conexão validada na TikTok Open API (" + version + ") para " + (label != null ? label : "conta oficial") + ".")
                        .validatedAt(Instant.now())
                        .build();
            }

            return SocialCredentialValidationDto.builder()
                    .valid(false)
                    .platform(channel.getPlatform())
                    .publishMode(channel.getPublishMode())
                    .remoteChecked(true)
                    .message("A API do TikTok recusou o token (HTTP " + res.statusCode() + "). Verifique o Access Token e os escopos aprovados.")
                    .validatedAt(Instant.now())
                    .build();
        } catch (Exception ex) {
            log.warn("Falha ao consultar TikTok API na validação: {}", ex.getMessage());
            return SocialCredentialValidationDto.builder()
                    .valid(false)
                    .platform(channel.getPlatform())
                    .publishMode(channel.getPublishMode())
                    .remoteChecked(true)
                    .message("Não foi possível contatar a API do TikTok agora: " + ex.getMessage())
                    .validatedAt(Instant.now())
                    .build();
        }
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
