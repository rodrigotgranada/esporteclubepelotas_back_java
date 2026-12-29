package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.socialmedia.dto.CreateSocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import com.esporteclubepelotas.api.modules.socialmedia.repository.SocialChannelRepository;
import com.esporteclubepelotas.api.modules.socialmedia.repository.SocialPostRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SocialMediaServiceTest {

    @Mock
    private SocialChannelRepository channelRepository;
    @Mock
    private SocialPostRepository postRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private PortalWebSocketHandler webSocketHandler;

    private SocialChannelPublisher channelPublisher;
    private SocialMediaService socialMediaService;

    private SocialChannel fbChannel;
    private SocialChannel igChannel;
    private SocialChannel tiktokChannel;

    @BeforeEach
    void setUp() {
        channelPublisher = new SocialChannelPublisher();
        socialMediaService = new SocialMediaService(
                channelRepository,
                postRepository,
                channelPublisher,
                storageService,
                webSocketHandler
        );

        fbChannel = SocialChannel.builder()
                .id("sc-facebook-001")
                .platform(SocialPlatform.FACEBOOK)
                .displayName("Facebook Oficial")
                .enabled(true)
                .publishMode(SocialPublishMode.PREVIEW)
                .bioLinkCta("Leia no portal:")
                .build();
        igChannel = SocialChannel.builder()
                .id("sc-instagram-001")
                .platform(SocialPlatform.INSTAGRAM)
                .displayName("Instagram (@ecpelotas)")
                .enabled(true)
                .publishMode(SocialPublishMode.PREVIEW)
                .bioLinkCta("Leia a matéria completa no link da bio / ecpelotas.com.br")
                .build();
        tiktokChannel = SocialChannel.builder()
                .id("sc-tiktok-001")
                .platform(SocialPlatform.TIKTOK)
                .displayName("TikTok Oficial")
                .enabled(false)
                .publishMode(SocialPublishMode.PREVIEW)
                .bioLinkCta("Veja mais em ecpelotas.com.br")
                .build();

        lenient().when(channelRepository.count()).thenReturn(3L);
        lenient().when(channelRepository.findAllByOrderByPlatformAsc())
                .thenReturn(List.of(fbChannel, igChannel, tiktokChannel));
        lenient().when(postRepository.save(any(SocialPost.class))).thenAnswer(inv -> {
            SocialPost p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            return p;
        });
    }

    @Test
    void createPost_buildsPhotoLinkCaptionForFacebookAndBioCtaForInstagramInSimulationMode() {
        CreateSocialPostDto dto = CreateSocialPostDto.builder()
                .newsArticleId("news-1")
                .newsTitle("Lobo vence na Boca do Lobo")
                .articleUrl("https://ecpelotas.com.br/noticias/lobo-vence")
                .imageUrl("/uploads/news/capa.png")
                .caption("Vitória gigante em casa!")
                .platforms(List.of(SocialPlatform.FACEBOOK, SocialPlatform.INSTAGRAM))
                .customCaptions(Map.of())
                .build();

        UserPrincipal principal = UserPrincipal.builder()
                .id("u-1")
                .name("Rodrigo Granada")
                .build();

        SocialPostDto result = socialMediaService.createPost(dto, principal);

        assertEquals(2, result.getTargets().size());
        var fbTarget = result.getTargets().stream()
                .filter(t -> t.getPlatform() == SocialPlatform.FACEBOOK)
                .findFirst().orElseThrow();
        var igTarget = result.getTargets().stream()
                .filter(t -> t.getPlatform() == SocialPlatform.INSTAGRAM)
                .findFirst().orElseThrow();

        assertEquals(SocialTargetStatus.SIMULATED, fbTarget.getTargetStatus());
        assertTrue(fbTarget.getCustomCaption().contains("https://ecpelotas.com.br/noticias/lobo-vence"));
        assertEquals(SocialTargetStatus.SIMULATED, igTarget.getTargetStatus());
        assertTrue(igTarget.getCustomCaption().contains("link da bio"));
        assertFalse(igTarget.getCustomCaption().contains("https://ecpelotas.com.br/noticias/lobo-vence"));
        verify(webSocketHandler).broadcastAfterCommit(eq("social-media"), eq("POST_CREATED"), anyString());
    }

    @Test
    void createPost_rejectsDisabledSubmoduleAndRejectsBlobImageUrl() {
        CreateSocialPostDto disabledDto = CreateSocialPostDto.builder()
                .articleUrl("https://ecpelotas.com.br/noticias/lobo-vence")
                .imageUrl("/uploads/news/capa.png")
                .caption("Teste")
                .platforms(List.of(SocialPlatform.TIKTOK))
                .build();

        assertThrows(BusinessException.class, () -> socialMediaService.createPost(disabledDto, null));

        CreateSocialPostDto blobDto = CreateSocialPostDto.builder()
                .articleUrl("https://ecpelotas.com.br/noticias/lobo-vence")
                .imageUrl("blob:https://ecpelotas.com.br/temp-123")
                .caption("Teste")
                .platforms(List.of(SocialPlatform.FACEBOOK))
                .build();

        assertThrows(BusinessException.class, () -> socialMediaService.createPost(blobDto, null));
    }
}
