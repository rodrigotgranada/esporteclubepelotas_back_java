package com.esporteclubepelotas.api.modules.news.workflow;

import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.entity.NewsStatus;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import com.esporteclubepelotas.api.modules.newsletter.entity.NewsletterSubscriber;
import com.esporteclubepelotas.api.modules.newsletter.repository.NewsletterSubscriberRepository;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.exception.NonRecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.handler.WorkflowStepHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class NewsPrepareAndSnapshotStepHandler implements WorkflowStepHandler {

    private final NewsArticleRepository articleRepository;
    private final NewsletterSubscriberRepository subscriberRepository;
    private final CacheManager cacheManager;

    @Override
    public String workflowType() {
        return NewsPublishWorkflowConstants.WORKFLOW_TYPE;
    }

    @Override
    public String stepName() {
        return NewsPublishWorkflowConstants.STEP_1_PREPARE_AND_SNAPSHOT;
    }

    @Override
    public String nextStep() {
        return NewsPublishWorkflowConstants.STEP_2_DISPATCH_EMAILS;
    }

    @Override
    public void execute(WorkflowExecution execution) {
        UUID articleId = parseArticleId(execution);
        NewsArticle article = articleRepository.findById(articleId)
                .orElseThrow(() -> new NonRecoverableWorkflowException("Matéria não encontrada: " + articleId));

        if (!article.isActive() || article.getStatus() != NewsStatus.PUBLISHED) {
            throw new NonRecoverableWorkflowException(
                    "Matéria inelegível para envio de newsletter (active="
                            + article.isActive() + ", status=" + article.getStatus() + ")."
            );
        }

        evictPublicNewsCaches();

        Map<String, Object> state = execution.getStepState() != null
                ? new HashMap<>(execution.getStepState())
                : new HashMap<>();

        if (!Boolean.TRUE.equals(state.get("snapshotReady"))) {
            Map<String, Object> snapshot = new HashMap<>();
            snapshot.put("title", article.getTitle());
            snapshot.put("subtitle", article.getSubtitle() != null ? article.getSubtitle() : "");
            snapshot.put("summary", article.getSummary() != null ? article.getSummary() : "");
            snapshot.put("categoryName", article.getCategory() != null ? article.getCategory().getName() : "");
            snapshot.put("coverImage", article.getCoverImage() != null ? article.getCoverImage() : "");
            snapshot.put("slug", article.getSlug());

            List<Map<String, String>> recipients = subscriberRepository.findByActiveTrue().stream()
                    .map(this::toRecipientMap)
                    .toList();

            state.put("articleSnapshot", snapshot);
            state.put("recipients", recipients);
            state.put("deliveredEmails", new ArrayList<String>());
            state.put("snapshotReady", true);
            state.put("preparedAt", Instant.now().toString());
            execution.setStepState(state);
        }

        log.info("[Workflow][Step1] Snapshot editorial preparado para matéria '{}' (slug={}).",
                article.getTitle(), article.getSlug());
    }

    private UUID parseArticleId(WorkflowExecution execution) {
        Object raw = execution.getPayload() != null ? execution.getPayload().get("articleId") : null;
        if (raw == null) {
            throw new NonRecoverableWorkflowException("Payload sem 'articleId'.");
        }
        try {
            return UUID.fromString(raw.toString().trim());
        } catch (IllegalArgumentException ex) {
            throw new NonRecoverableWorkflowException("articleId inválido no payload: " + raw, ex);
        }
    }

    private Map<String, String> toRecipientMap(NewsletterSubscriber sub) {
        Map<String, String> map = new HashMap<>();
        map.put("email", sub.getEmail());
        map.put("unsubscribeToken", sub.getUnsubscribeToken() != null ? sub.getUnsubscribeToken() : "");
        return map;
    }

    private void evictPublicNewsCaches() {
        for (String cacheName : List.of("news_featured", "news_categories")) {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.clear();
            }
        }
    }
}
