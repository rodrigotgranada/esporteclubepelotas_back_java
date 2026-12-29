package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.socialmedia.dto.CreateSocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialChannelDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.UpdateSocialChannelDto;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPostTarget;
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
        String url = MediaUploadSanitizer.uploadAndVerify(
                file,
                "social-media",
                "social-post-" + System.currentTimeMillis() + ".png",
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar arte da postagem social."
        );
        return Map.of("url", url);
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
        String cleanArticleUrl = validateHttpUrl(
                dto.getArticleUrl(),
                "O link da matéria deve começar com http:// ou https://."
        );

        List<SocialPlatform> uniquePlatforms = dto.getPlatforms().stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (uniquePlatforms.isEmpty()) {
            throw new BusinessException("Selecione pelo menos uma rede social ativa.", HttpStatus.BAD_REQUEST);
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
                .caption(dto.getCaption().trim())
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
