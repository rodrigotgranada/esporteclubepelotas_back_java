package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.security.SecretCryptoService;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.socialmedia.dto.CreateSocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialChannelCredentialsDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialChannelDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialCredentialValidationDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.UpdateSocialChannelCredentialsDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.UpdateSocialChannelDto;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPostTarget;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlacement;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import com.esporteclubepelotas.api.modules.socialmedia.repository.SocialChannelRepository;
import com.esporteclubepelotas.api.modules.socialmedia.repository.SocialPostRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SocialMediaService {

    private final SocialChannelRepository channelRepository;
    private final SocialPostRepository postRepository;
    private final SocialChannelPublisher channelPublisher;
    private final StorageService storageService;
    private final PortalWebSocketHandler webSocketHandler;
    private final SecretCryptoService cryptoService;
    private final SocialChannelCredentialValidator credentialValidator;

    @Transactional(readOnly = true)
    public List<SocialChannelDto> listChannels() {
        ensureDefaultChannelsSeeded();
        return channelRepository.findAllByOrderByPlatformAsc().stream()
                .map(SocialChannelDto::fromEntity)
                .toList();
    }

    @Transactional
    public SocialChannelDto toggleChannel(SocialPlatform platform) {
        ensureDefaultChannelsSeeded();
        SocialChannel channel = channelRepository.findByPlatform(platform)
                .orElseThrow(() -> new ResourceNotFoundException("Canal social não encontrado: " + platform));
        channel.setEnabled(!channel.isEnabled());
        SocialChannel saved = channelRepository.save(channel);
        webSocketHandler.broadcastAfterCommit("social-media", "CHANNEL_TOGGLED", platform.name());
        return SocialChannelDto.fromEntity(saved);
    }

    @Transactional
    public SocialChannelDto updateChannel(SocialPlatform platform, UpdateSocialChannelDto dto) {
        ensureDefaultChannelsSeeded();
        SocialChannel channel = channelRepository.findByPlatform(platform)
                .orElseThrow(() -> new ResourceNotFoundException("Canal social não encontrado: " + platform));

        if (dto.getEnabled() != null) {
            channel.setEnabled(dto.getEnabled());
        }
        if (dto.getAccountHandle() != null) {
            String cleanHandle = dto.getAccountHandle().trim();
            channel.setAccountHandle(cleanHandle.isEmpty() ? null : cleanHandle);
        }
        if (dto.getBioLinkCta() != null) {
            String cleanCta = dto.getBioLinkCta().trim();
            channel.setBioLinkCta(cleanCta.isEmpty() ? null : cleanCta);
        }

        SocialChannel saved = channelRepository.save(channel);
        webSocketHandler.broadcastAfterCommit("social-media", "CHANNEL_UPDATED", platform.name());
        return SocialChannelDto.fromEntity(saved);
    }

    public Map<String, String> uploadImage(MultipartFile file) {
        return uploadMedia(file);
    }

    public Map<String, String> uploadMedia(MultipartFile file) {
        var validated = MediaUploadSanitizer.validateFile(file, MediaUploadSanitizer.MediaKind.IMAGE_OR_VIDEO);
        String url = MediaUploadSanitizer.uploadAndVerify(
                file,
                "social-media",
                "social-post-" + System.currentTimeMillis() + "." + validated.extension(),
                MediaUploadSanitizer.MediaKind.IMAGE_OR_VIDEO,
                storageService,
                "Falha ao enviar mídia da postagem social."
        );
        String mediaType = validated.contentType().startsWith("video/") ? "VIDEO" : "IMAGE";
        return Map.of("url", url, "mediaType", mediaType);
    }

    @Transactional(readOnly = true)
    public List<SocialPostDto> listPosts() {
        return postRepository.findAllWithTargetsOrderByCreatedAtDesc().stream()
                .map(SocialPostDto::fromEntity)
                .toList();
    }

    @Transactional
    public SocialPostDto createPost(CreateSocialPostDto dto, UserPrincipal principal) {
        ensureDefaultChannelsSeeded();

        String cleanImageUrl = MediaUploadSanitizer.sanitizeNullableUrl(dto.getImageUrl());
        if (cleanImageUrl == null) {
            throw new BusinessException(
                    "Envie ou selecione uma imagem válida para a postagem.",
                    HttpStatus.BAD_REQUEST
            );
        }
        String rawArticleUrl = dto.getArticleUrl() != null ? dto.getArticleUrl().trim() : "";
        String cleanArticleUrl = rawArticleUrl.isEmpty()
                ? null
                : validateHttpUrl(
                        rawArticleUrl,
                        "O link da matéria deve começar com http:// ou https://."
                );

        List<SocialPlatform> uniquePlatforms = dto.getPlatforms().stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (uniquePlatforms.isEmpty()) {
            throw new BusinessException("Selecione pelo menos uma rede social ativa.", HttpStatus.BAD_REQUEST);
        }

        SocialPlacement placement = dto.getPlacement() != null ? dto.getPlacement() : SocialPlacement.FEED;
        String cleanCaption = dto.getCaption() != null ? dto.getCaption().trim() : "";
        if (placement == SocialPlacement.FEED && cleanCaption.isEmpty()) {
            throw new BusinessException("Escreva a descrição da postagem no Feed.", HttpStatus.BAD_REQUEST);
        }
        if (placement == SocialPlacement.STORY && uniquePlatforms.contains(SocialPlatform.TIKTOK)) {
            throw new BusinessException(
                    "O TikTok não suporta publicação separada de Stories pela API. Desmarque o TikTok para postar no modo Story.",
                    HttpStatus.BAD_REQUEST
            );
        }

        Map<SocialPlatform, SocialChannel> channelsByPlatform = new EnumMap<>(SocialPlatform.class);
        for (SocialChannel ch : channelRepository.findAllByOrderByPlatformAsc()) {
            channelsByPlatform.put(ch.getPlatform(), ch);
        }

        for (SocialPlatform platform : uniquePlatforms) {
            SocialChannel ch = channelsByPlatform.get(platform);
            if (ch == null) {
                throw new ResourceNotFoundException("Canal social não encontrado: " + platform);
            }
            if (!ch.isEnabled()) {
                throw new BusinessException(
                        "A rede social " + ch.getDisplayName() + " está desativada no módulo Redes Sociais.",
                        HttpStatus.BAD_REQUEST
                );
            }
        }

        SocialPost post = SocialPost.builder()
                .newsArticleId(dto.getNewsArticleId() != null && !dto.getNewsArticleId().isBlank() ? dto.getNewsArticleId().trim() : null)
                .newsTitle(dto.getNewsTitle() != null && !dto.getNewsTitle().isBlank() ? dto.getNewsTitle().trim() : null)
                .articleUrl(cleanArticleUrl)
                .imageUrl(cleanImageUrl)
                .mediaType(dto.getMediaType() != null ? dto.getMediaType() : SocialMediaType.IMAGE)
                .placement(placement)
                .caption(cleanCaption)
                .createdByUserId(principal != null ? principal.getId() : null)
                .createdByName(principal != null ? principal.getName() : "Gestão")
                .targets(new ArrayList<>())
                .build();

        post = postRepository.save(post);

        Map<SocialPlatform, String> customCaptions = dto.getCustomCaptions() != null
                ? dto.getCustomCaptions()
                : Collections.emptyMap();

        for (SocialPlatform platform : uniquePlatforms) {
            SocialChannel channel = channelsByPlatform.get(platform);
            String finalCaption = channelPublisher.buildPlatformCaption(
                    channel,
                    post.getCaption(),
                    post.getArticleUrl(),
                    customCaptions.get(platform)
            );
            var execution = channelPublisher.execute(channel, post, finalCaption);

            SocialPostTarget target = SocialPostTarget.builder()
                    .socialPost(post)
                    .platform(platform)
                    .channelEnabledSnapshot(channel.isEnabled())
                    .customCaption(finalCaption)
                    .targetStatus(execution.status())
                    .externalPostId(execution.externalPostId())
                    .externalPostUrl(execution.externalPostUrl())
                    .errorMessage(execution.errorMessage())
                    .publishedAt(execution.publishedAt())
                    .build();

            post.getTargets().add(target);
        }

        SocialPost saved = postRepository.save(post);
        webSocketHandler.broadcastAfterCommit("social-media", "POST_CREATED", saved.getId().toString());
        return SocialPostDto.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<SocialChannelCredentialsDto> listChannelCredentials() {
        ensureDefaultChannelsSeeded();
        return channelRepository.findAllByOrderByPlatformAsc().stream()
                .map(this::toCredentialsDto)
                .toList();
    }

    @Transactional
    public SocialChannelCredentialsDto updateChannelCredentials(
            SocialPlatform platform,
            UpdateSocialChannelCredentialsDto dto
    ) {
        ensureDefaultChannelsSeeded();
        SocialChannel channel = channelRepository.findByPlatform(platform)
                .orElseThrow(() -> new ResourceNotFoundException("Canal social não encontrado: " + platform));

        if (dto.getEnabled() != null) {
            channel.setEnabled(dto.getEnabled());
        }
        if (dto.getPublishMode() != null) {
            channel.setPublishMode(dto.getPublishMode());
        }
        if (dto.getDisplayName() != null && !dto.getDisplayName().isBlank()) {
            channel.setDisplayName(dto.getDisplayName().trim());
        }
        if (dto.getAccountHandle() != null) {
            channel.setAccountHandle(trimToNull(dto.getAccountHandle()));
        }
        if (dto.getBioLinkCta() != null) {
            channel.setBioLinkCta(trimToNull(dto.getBioLinkCta()));
        }
        if (dto.getAppId() != null) {
            channel.setAppId(trimToNull(dto.getAppId()));
        }
        if (Boolean.TRUE.equals(dto.getClearAppSecret())) {
            channel.setEncryptedAppSecret(null);
        }
        if (dto.getAppSecret() != null && !dto.getAppSecret().isBlank()) {
            channel.setEncryptedAppSecret(cryptoService.encrypt(dto.getAppSecret()));
        }
        if (dto.getExternalAccountId() != null) {
            channel.setExternalAccountId(trimToNull(dto.getExternalAccountId()));
        }
        if (Boolean.TRUE.equals(dto.getClearAccessToken())) {
            channel.setEncryptedAccessToken(null);
        }
        if (dto.getAccessToken() != null && !dto.getAccessToken().isBlank()) {
            channel.setEncryptedAccessToken(cryptoService.encrypt(dto.getAccessToken()));
        }
        if (Boolean.TRUE.equals(dto.getClearRefreshToken())) {
            channel.setEncryptedRefreshToken(null);
        }
        if (dto.getRefreshToken() != null && !dto.getRefreshToken().isBlank()) {
            channel.setEncryptedRefreshToken(cryptoService.encrypt(dto.getRefreshToken()));
        }
        if (dto.getApiVersion() != null) {
            channel.setApiVersion(trimToNull(dto.getApiVersion()));
        }
        if (dto.getRedirectUri() != null) {
            channel.setRedirectUri(trimToNull(dto.getRedirectUri()));
        }
        if (dto.getDefaultPrivacyLevel() != null) {
            channel.setDefaultPrivacyLevel(trimToNull(dto.getDefaultPrivacyLevel()));
        }
        if (dto.getTokenExpiresAt() != null) {
            channel.setTokenExpiresAt(dto.getTokenExpiresAt());
        }

        if (channel.getPublishMode() == SocialPublishMode.LIVE) {
            List<String> missing = credentialValidator.findMissingRequiredFields(channel);
            if (!missing.isEmpty()) {
                throw new BusinessException(
                        "Para ativar o modo Produção (LIVE) no " + channel.getDisplayName()
                                + ", preencha: " + String.join(", ", missing) + ".",
                        HttpStatus.BAD_REQUEST
                );
            }
        }

        SocialChannel saved = channelRepository.save(channel);
        webSocketHandler.broadcastAfterCommit("social-media", "CHANNEL_CREDENTIALS_UPDATED", platform.name());
        return toCredentialsDto(saved);
    }

    @Transactional
    public SocialCredentialValidationDto validateChannelCredentials(SocialPlatform platform) {
        ensureDefaultChannelsSeeded();
        SocialChannel channel = channelRepository.findByPlatform(platform)
                .orElseThrow(() -> new ResourceNotFoundException("Canal social não encontrado: " + platform));
        SocialCredentialValidationDto result = credentialValidator.validate(channel);
        if (result.isValid()) {
            channel.setLastValidatedAt(result.getValidatedAt());
            channelRepository.save(channel);
            webSocketHandler.broadcastAfterCommit("social-media", "CHANNEL_VALIDATED", platform.name());
        }
        return result;
    }

    private SocialChannelCredentialsDto toCredentialsDto(SocialChannel entity) {
        String plainSecret = cryptoService.decryptOrNull(entity.getEncryptedAppSecret());
        String plainToken = cryptoService.decryptOrNull(entity.getEncryptedAccessToken());
        String plainRefresh = cryptoService.decryptOrNull(entity.getEncryptedRefreshToken());

        boolean hasAppSecret = plainSecret != null && !plainSecret.isBlank();
        boolean hasAccessToken = plainToken != null && !plainToken.isBlank();
        boolean hasRefreshToken = plainRefresh != null && !plainRefresh.isBlank();

        return SocialChannelCredentialsDto.builder()
                .id(entity.getId())
                .platform(entity.getPlatform())
                .displayName(entity.getDisplayName())
                .enabled(entity.isEnabled())
                .publishMode(entity.getPublishMode())
                .accountHandle(entity.getAccountHandle())
                .bioLinkCta(entity.getBioLinkCta())
                .appId(entity.getAppId())
                .hasAppSecret(hasAppSecret)
                .appSecretMasked(cryptoService.maskSecret(plainSecret))
                .externalAccountId(entity.getExternalAccountId())
                .hasAccessToken(hasAccessToken)
                .accessTokenMasked(cryptoService.maskSecret(plainToken))
                .hasRefreshToken(hasRefreshToken)
                .refreshTokenMasked(cryptoService.maskSecret(plainRefresh))
                .apiVersion(entity.getApiVersion())
                .redirectUri(entity.getRedirectUri())
                .defaultPrivacyLevel(entity.getDefaultPrivacyLevel())
                .tokenExpiresAt(entity.getTokenExpiresAt())
                .lastValidatedAt(entity.getLastValidatedAt())
                .connected(hasAccessToken)
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Transactional
    public void deletePost(UUID id) {
        SocialPost post = postRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Postagem social não encontrada: " + id));
        postRepository.delete(post);
        webSocketHandler.broadcastAfterCommit("social-media", "POST_DELETED", id.toString());
    }

    private void ensureDefaultChannelsSeeded() {
        if (channelRepository.count() >= 3) {
            return;
        }
        seedIfMissing("sc-facebook-001", SocialPlatform.FACEBOOK, "Facebook Oficial", "Esporte Clube Pelotas",
                "Confira todos os detalhes no portal oficial:");
        seedIfMissing("sc-instagram-001", SocialPlatform.INSTAGRAM, "Instagram (@ecpelotas)", "@ecpelotas",
                "Leia a matéria completa no link da bio / ecpelotas.com.br");
        seedIfMissing("sc-tiktok-001", SocialPlatform.TIKTOK, "TikTok Oficial", "@ecpelotas",
                "Veja a cobertura completa em ecpelotas.com.br");
    }

    private void seedIfMissing(String id, SocialPlatform platform, String displayName, String handle, String cta) {
        if (channelRepository.findByPlatform(platform).isEmpty()) {
            channelRepository.save(SocialChannel.builder()
                    .id(id)
                    .platform(platform)
                    .displayName(displayName)
                    .enabled(true)
                    .publishMode(SocialPublishMode.PREVIEW)
                    .accountHandle(handle)
                    .bioLinkCta(cta)
                    .apiVersion(platform == SocialPlatform.TIKTOK ? "v2" : "v21.0")
                    .defaultPrivacyLevel(platform == SocialPlatform.TIKTOK ? "SELF_ONLY" : null)
                    .build());
        }
    }

    private String validateHttpUrl(String rawUrl, String errorMessage) {
        String trimmed = rawUrl != null ? rawUrl.trim() : "";
        try {
            URI parsed = URI.create(trimmed);
            String scheme = parsed.getScheme() != null ? parsed.getScheme().toLowerCase(Locale.ROOT) : "";
            if ((!"http".equals(scheme) && !"https".equals(scheme))
                    || parsed.getHost() == null || parsed.getHost().isBlank()) {
                throw new BusinessException(errorMessage, HttpStatus.BAD_REQUEST);
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(errorMessage, HttpStatus.BAD_REQUEST);
        }
    }
}
