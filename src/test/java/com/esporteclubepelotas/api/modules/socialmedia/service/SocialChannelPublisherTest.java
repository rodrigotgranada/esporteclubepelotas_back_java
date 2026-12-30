package com.esporteclubepelotas.api.modules.socialmedia.service;

import com.esporteclubepelotas.api.common.security.SecretCryptoService;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlacement;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SocialChannelPublisherTest {

    @Mock
    private HttpClient httpClient;

    private SecretCryptoService cryptoService;
    private SocialChannelPublisher publisher;

    @BeforeEach
    void setUp() {
        cryptoService = new SecretCryptoService();
        ReflectionTestUtils.setField(cryptoService, "rawSecret", "unit-test-encryption-secret-ecpelotas-1908");
        cryptoService.init();

        publisher = new SocialChannelPublisher(
                cryptoService,
                new ObjectMapper(),
                httpClient,
                "https://api.esporteclubepelotas.com.br",
                "https://esporteclubepelotas.com.br",
                0L
        );
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> mockResponse(int statusCode, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(statusCode);
        lenient().when(response.body()).thenReturn(body);
        return response;
    }

    @Test
    @SuppressWarnings("unchecked")
    void execute_publishesFacebookPhotoInLiveModeAndResolvesPublicUrl() throws Exception {
        SocialChannel fb = SocialChannel.builder()
                .platform(SocialPlatform.FACEBOOK)
                .displayName("Facebook Oficial")
                .publishMode(SocialPublishMode.LIVE)
                .externalAccountId("1536210846240787")
                .encryptedAccessToken(cryptoService.encrypt("EAATEST_FB_TOKEN"))
                .apiVersion("v21.0")
                .build();

        SocialPost post = SocialPost.builder()
                .id(UUID.randomUUID())
                .articleUrl("https://esporteclubepelotas.com.br/noticias/vitoria")
                .imageUrl("/uploads/social-media/arte.png")
                .mediaType(SocialMediaType.IMAGE)
                .caption("Vitória do Lobo!")
                .build();

        HttpResponse<String> fbRes = mockResponse(200, "{\"id\":\"111\",\"post_id\":\"1536210846240787_999\"}");
        HttpResponse<String> permalinkRes = mockResponse(200, "{\"permalink_url\":\"https://www.facebook.com/TestesPortalECP/posts/999\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(fbRes, permalinkRes);

        var result = publisher.execute(fb, post, "Vitória do Lobo!\n\nhttps://esporteclubepelotas.com.br/noticias/vitoria");

        assertEquals(SocialTargetStatus.PUBLISHED, result.status());
        assertEquals("1536210846240787_999", result.externalPostId());
        assertEquals("https://www.facebook.com/TestesPortalECP/posts/999", result.externalPostUrl());
        assertEquals("https://api.esporteclubepelotas.com.br/uploads/social-media/arte.png",
                publisher.resolvePublicMediaUrl("/uploads/social-media/arte.png"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void execute_publishesInstagramStoryAndFacebookPhotoStory() throws Exception {
        SocialChannel ig = SocialChannel.builder()
                .platform(SocialPlatform.INSTAGRAM)
                .displayName("Instagram (@ecpelotas)")
                .publishMode(SocialPublishMode.LIVE)
                .externalAccountId("17841466631792787")
                .encryptedAccessToken(cryptoService.encrypt("EAATEST_IG_TOKEN"))
                .apiVersion("v21.0")
                .build();
        SocialChannel fb = SocialChannel.builder()
                .platform(SocialPlatform.FACEBOOK)
                .displayName("Facebook Oficial")
                .publishMode(SocialPublishMode.LIVE)
                .externalAccountId("1536210846240787")
                .encryptedAccessToken(cryptoService.encrypt("EAATEST_FB_TOKEN"))
                .apiVersion("v21.0")
                .build();

        SocialPost storyPost = SocialPost.builder()
                .id(UUID.randomUUID())
                .imageUrl("/uploads/social-media/story.png")
                .mediaType(SocialMediaType.IMAGE)
                .placement(SocialPlacement.STORY)
                .caption("")
                .build();

        HttpResponse<String> ig1 = mockResponse(200, "{\"id\":\"ig-story-container\"}");
        HttpResponse<String> ig2 = mockResponse(200, "{\"status_code\":\"FINISHED\"}");
        HttpResponse<String> ig3 = mockResponse(200, "{\"id\":\"ig-story-999\"}");
        HttpResponse<String> ig4 = mockResponse(200, "{\"permalink\":\"https://www.instagram.com/stories/rodrigotgranada/999/\"}");
        HttpResponse<String> fbPhoto = mockResponse(200, "{\"id\":\"photo-unpub-1\"}");
        HttpResponse<String> fbStory = mockResponse(200, "{\"success\":true,\"post_id\":\"fb-story-1\"}");

        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(ig1, ig2, ig3, ig4, fbPhoto, fbStory);

        var igResult = publisher.execute(ig, storyPost, "");
        assertEquals(SocialTargetStatus.PUBLISHED, igResult.status());
        assertEquals("https://www.instagram.com/stories/rodrigotgranada/999/", igResult.externalPostUrl());

        var fbResult = publisher.execute(fb, storyPost, "");
        assertEquals(SocialTargetStatus.PUBLISHED, fbResult.status());
        assertEquals("fb-story-1", fbResult.externalPostId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void execute_publishesInstagramReelsVideoWithPollingAndPermalink() throws Exception {
        SocialChannel ig = SocialChannel.builder()
                .platform(SocialPlatform.INSTAGRAM)
                .displayName("Instagram (@ecpelotas)")
                .publishMode(SocialPublishMode.LIVE)
                .externalAccountId("17841466631792787")
                .encryptedAccessToken(cryptoService.encrypt("EAATEST_IG_TOKEN"))
                .apiVersion("v21.0")
                .build();

        SocialPost post = SocialPost.builder()
                .id(UUID.randomUUID())
                .articleUrl("https://esporteclubepelotas.com.br/noticias/treino")
                .imageUrl("https://api.esporteclubepelotas.com.br/uploads/social-media/treino.mp4")
                .mediaType(SocialMediaType.VIDEO)
                .caption("Bastidores do treino")
                .build();

        HttpResponse<String> r1 = mockResponse(200, "{\"id\":\"container-123\"}");
        HttpResponse<String> r2 = mockResponse(200, "{\"status_code\":\"FINISHED\"}");
        HttpResponse<String> r3 = mockResponse(200, "{\"id\":\"media-456\"}");
        HttpResponse<String> r4 = mockResponse(200, "{\"permalink\":\"https://www.instagram.com/reel/ABC123/\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(r1, r2, r3, r4);

        var result = publisher.execute(ig, post, "Bastidores do treino\n\nLeia no link da bio");

        assertEquals(SocialTargetStatus.PUBLISHED, result.status());
        assertEquals("media-456", result.externalPostId());
        assertEquals("https://www.instagram.com/reel/ABC123/", result.externalPostUrl());
        verify(httpClient, times(4)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void execute_returnsFailedWithMetaErrorMessageWhenGraphRejectsRequest() throws Exception {
        SocialChannel fb = SocialChannel.builder()
                .platform(SocialPlatform.FACEBOOK)
                .displayName("Facebook Oficial")
                .publishMode(SocialPublishMode.LIVE)
                .externalAccountId("1536210846240787")
                .encryptedAccessToken(cryptoService.encrypt("EXPIRED_TOKEN"))
                .apiVersion("v21.0")
                .build();

        SocialPost post = SocialPost.builder()
                .id(UUID.randomUUID())
                .articleUrl("https://esporteclubepelotas.com.br/noticias/teste")
                .imageUrl("https://api.esporteclubepelotas.com.br/uploads/social-media/arte.png")
                .mediaType(SocialMediaType.IMAGE)
                .caption("Teste")
                .build();

        HttpResponse<String> errRes = mockResponse(400, "{\"error\":{\"message\":\"Error validating access token\"}}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(errRes);

        var result = publisher.execute(fb, post, "Teste");

        assertEquals(SocialTargetStatus.FAILED, result.status());
        assertTrue(result.errorMessage().contains("Error validating access token"));
    }
}
