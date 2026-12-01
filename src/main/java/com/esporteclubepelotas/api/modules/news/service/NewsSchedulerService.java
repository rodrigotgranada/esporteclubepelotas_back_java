package com.esporteclubepelotas.api.modules.news.service;

import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.entity.NewsStatus;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import com.esporteclubepelotas.api.modules.news.workflow.NewsPublishWorkflowOutbox;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NewsSchedulerService {

    private final NewsArticleRepository articleRepository;
    private final PortalWebSocketHandler webSocketHandler;
    private final NewsPublishWorkflowOutbox newsPublishWorkflowOutbox;
    private final CacheManager cacheManager;

    @Scheduled(cron = "0 * * * * *")
    @Transactional
    public void handleScheduledNewsPublishing() {
        Instant now = Instant.now();
        try {
            if (!articleRepository.existsByIsActiveTrueAndStatusAndPublishedAtLessThanEqual(NewsStatus.SCHEDULED, now)) {
                return;
            }

            List<NewsArticle> dueForNewsletter = articleRepository.findDueScheduledNewsletterArticles(now);
            if (!dueForNewsletter.isEmpty()) {
                for (NewsArticle article : dueForNewsletter) {
                    article.setNewsletterSentAt(now);
                }
                articleRepository.saveAll(dueForNewsletter);
            }

            int publishedCount = articleRepository.publishScheduledArticles(now);
            if (publishedCount > 0) {
                Cache featuredCache = cacheManager.getCache("news_featured");
                if (featuredCache != null) {
                    featuredCache.clear();
                }
                log.info("[NewsScheduler] Publicadas {} matéria(s) agendada(s) automaticamente.", publishedCount);
                webSocketHandler.broadcastAfterCommit("news", "SCHEDULED_PUBLISHED", null, null);
                for (NewsArticle article : dueForNewsletter) {
                    newsPublishWorkflowOutbox.enqueueArticlePublication(article);
                }
            }
        } catch (Exception ex) {
            log.error("[NewsScheduler] Erro ao reconciliar matérias agendadas: {}", ex.getMessage(), ex);
        }
    }
}
