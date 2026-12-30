package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.security.SecretCryptoService;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.socialmedia.dto.CreateSocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialChannelCredentialsDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialCredentialValidationDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.UpdateSocialChannelCredentialsDto;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlacement;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import com.esporteclubepelotas.api.modules.socialmedia.repository.SocialChannelRepository;
import com.esporteclubepelotas.api.modules.socialmedia.repository.SocialPostRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    private SecretCryptoService cryptoService;
    private SocialChannelCredentialValidator credentialValidator;
    private SocialChannelPublisher channelPublisher;
    private SocialMediaService socialMediaService;

    private SocialChannel fbChannel;
    private SocialChannel igChannel;
    private SocialChannel tiktokChannel;

    @BeforeEach
    void setUp() {
        cryptoService = new SecretCryptoService();
        ReflectionTestUtils.setField(cryptoService, "rawSecret", "unit-test-encryption-secret-ecpelotas-1908");
        cryptoService.init();

        credentialValidator = spy(new SocialChannelCredentialValidator(cryptoService, new ObjectMapper()));
        channelPublisher = new SocialChannelPublisher(
                cryptoService,
                new ObjectMapper(),
                "https://api.ecpelotas.com.br",
                "https://ecpelotas.com.br"
        );
        socialMediaService = new SocialMediaService(
                channelRepository,
                postRepository,
                channelPublisher,
                storageService,
                webSocketHandler,
                cryptoService,
                credentialValidator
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

    @Test
    void updateChannelCredentials_encryptsSecretsMasksResponseAndValidatesLiveRequirements() {
        when(channelRepository.findByPlatform(SocialPlatform.FACEBOOK)).thenReturn(Optional.of(fbChannel));
        when(channelRepository.save(any(SocialChannel.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateSocialChannelCredentialsDto dto = UpdateSocialChannelCredentialsDto.builder()
                .publishMode(SocialPublishMode.PREVIEW)
                .appId("1234567890")
                .appSecret("super-meta-app-secret-key")
                .externalAccountId("9988776655")
                .accessToken("EAA_LONG_LIVED_FACEBOOK_PAGE_TOKEN")
                .apiVersion("v21.0")
                .build();

        SocialChannelCredentialsDto saved = socialMediaService.updateChannelCredentials(SocialPlatform.FACEBOOK, dto);

        assertEquals("1234567890", saved.getAppId());
        assertEquals("9988776655", saved.getExternalAccountId());
        assertTrue(saved.isHasAppSecret());
        assertTrue(saved.isHasAccessToken());
        assertTrue(saved.isConnected());
        assertFalse(saved.getAppSecretMasked().contains("super-meta-app-secret-key"));
        assertFalse(saved.getAccessTokenMasked().contains("EAA_LONG_LIVED"));
        assertTrue(fbChannel.getEncryptedAppSecret().startsWith("enc:v1:"));
        assertTrue(fbChannel.getEncryptedAccessToken().startsWith("enc:v1:"));

        // Limpa o token e tenta ativar LIVE -> deve rejeitar por falta do Access Token
        UpdateSocialChannelCredentialsDto invalidLiveDto = UpdateSocialChannelCredentialsDto.builder()
                .publishMode(SocialPublishMode.LIVE)
                .clearAccessToken(true)
                .build();

        assertThrows(BusinessException.class,
                () -> socialMediaService.updateChannelCredentials(SocialPlatform.FACEBOOK, invalidLiveDto));
    }

    @Test
    void validateChannelCredentials_updatesLastValidatedAtWhenRemoteCheckPasses() {
        fbChannel.setAppId("meta-app-1");
        fbChannel.setEncryptedAppSecret(cryptoService.encrypt("secret-meta-1"));
        fbChannel.setExternalAccountId("page-1");
        fbChannel.setEncryptedAccessToken(cryptoService.encrypt("token-meta-1"));
        when(channelRepository.findByPlatform(SocialPlatform.FACEBOOK)).thenReturn(Optional.of(fbChannel));
        when(channelRepository.save(any(SocialChannel.class))).thenAnswer(inv -> inv.getArgument(0));

        doReturn(SocialCredentialValidationDto.builder()
                .valid(true)
                .platform(SocialPlatform.FACEBOOK)
                .publishMode(SocialPublishMode.PREVIEW)
                .remoteChecked(true)
                .accountLabel("Esporte Clube Pelotas")
                .message("Conexão validada")
                .validatedAt(Instant.parse("2026-12-29T20:00:00Z"))
                .build())
                .when(credentialValidator)
                .validate(fbChannel);

        SocialCredentialValidationDto result = socialMediaService.validateChannelCredentials(SocialPlatform.FACEBOOK);

        assertTrue(result.isValid());
        assertEquals(Instant.parse("2026-12-29T20:00:00Z"), fbChannel.getLastValidatedAt());
        verify(webSocketHandler).broadcastAfterCommit("social-media", "CHANNEL_VALIDATED", "FACEBOOK");
    }

    @Test
    void createPost_preservesVideoMediaTypeAndSanitizerValidatesMp4MagicBytes() {
        byte[] validMp4Header = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2'};
        var validated = MediaUploadSanitizer.validateBytes(validMp4Header, MediaUploadSanitizer.MediaKind.VIDEO);
        assertEquals("mp4", validated.extension());
        assertEquals("video/mp4", validated.contentType());

        byte[] invalidScript = "<html><script>alert(1)</script></html>".getBytes();
        assertThrows(BusinessException.class,
                () -> MediaUploadSanitizer.validateBytes(invalidScript, MediaUploadSanitizer.MediaKind.IMAGE_OR_VIDEO));

        CreateSocialPostDto videoDto = CreateSocialPostDto.builder()
                .articleUrl("https://ecpelotas.com.br/noticias/treino-lobo")
                .imageUrl("/uploads/social-media/treino.mp4")
                .mediaType(SocialMediaType.VIDEO)
                .caption("Bastidores do treino!")
                .platforms(List.of(SocialPlatform.INSTAGRAM))
                .build();

        SocialPostDto result = socialMediaService.createPost(videoDto, null);
        assertEquals(SocialMediaType.VIDEO, result.getMediaType());
    }

    @Test
    void createPost_allowsStandalonePostWithoutArticleUrlAndOmitsBioCta() {
        CreateSocialPostDto standaloneDto = CreateSocialPostDto.builder()
                .articleUrl("   ")
                .imageUrl("/uploads/social-media/aniversario.png")
                .caption("Parabéns ao nosso torcedor!")
                .platforms(List.of(SocialPlatform.FACEBOOK, SocialPlatform.INSTAGRAM))
                .build();

        SocialPostDto result = socialMediaService.createPost(standaloneDto, null);

        assertNull(result.getArticleUrl());
        assertEquals(2, result.getTargets().size());
        result.getTargets().forEach(t -> assertEquals("Parabéns ao nosso torcedor!", t.getCustomCaption()));
    }

    @Test
    void createPost_allowsStoryWithoutCaptionAndRejectsTikTokInStoryPlacement() {
        CreateSocialPostDto storyDto = CreateSocialPostDto.builder()
                .imageUrl("/uploads/social-media/story.png")
                .placement(SocialPlacement.STORY)
                .caption("")
                .platforms(List.of(SocialPlatform.INSTAGRAM))
                .build();

        SocialPostDto savedStory = socialMediaService.createPost(storyDto, null);
        assertEquals(SocialPlacement.STORY, savedStory.getPlacement());
        assertEquals(SocialTargetStatus.SIMULATED, savedStory.getTargets().get(0).getTargetStatus());

        tiktokChannel.setEnabled(true);
        CreateSocialPostDto tiktokStoryDto = CreateSocialPostDto.builder()
                .imageUrl("/uploads/social-media/story.png")
                .placement(SocialPlacement.STORY)
                .caption("")
                .platforms(List.of(SocialPlatform.TIKTOK))
                .build();

        assertThrows(BusinessException.class, () -> socialMediaService.createPost(tiktokStoryDto, null));
    }
}
