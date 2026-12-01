package com.esporteclubepelotas.api.modules.news.workflow;

import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.workflow.service.WorkflowOutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class NewsPublishWorkflowOutbox {

    private final WorkflowOutboxService workflowOutboxService;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueArticlePublication(NewsArticle article) {
        if (article == null || article.getId() == null) {
            return;
        }
        Map<String, Object> payload = Map.of(
                "articleId", article.getId().toString(),
                "slug", article.getSlug() != null ? article.getSlug() : ""
        );
        workflowOutboxService.enqueueIdempotent(
                NewsPublishWorkflowConstants.WORKFLOW_TYPE,
                NewsPublishWorkflowConstants.businessKey(article.getId()),
                NewsPublishWorkflowConstants.STEP_1_PREPARE_AND_SNAPSHOT,
                payload,
                NewsPublishWorkflowConstants.DEFAULT_MAX_ATTEMPTS
        );
    }
}
