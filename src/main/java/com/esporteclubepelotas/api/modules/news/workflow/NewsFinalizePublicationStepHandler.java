package com.esporteclubepelotas.api.modules.news.workflow;

import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.exception.NonRecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.handler.WorkflowStepHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class NewsFinalizePublicationStepHandler implements WorkflowStepHandler {

    private final NewsArticleRepository articleRepository;
    private final PortalWebSocketHandler webSocketHandler;

    @Override
    public String workflowType() {
        return NewsPublishWorkflowConstants.WORKFLOW_TYPE;
    }

    @Override
    public String stepName() {
        return NewsPublishWorkflowConstants.STEP_3_FINALIZE_PUBLICATION;
    }

    @Override
    public String nextStep() {
        return null;
    }

    @Override
    public void execute(WorkflowExecution execution) {
        Object rawId = execution.getPayload() != null ? execution.getPayload().get("articleId") : null;
        if (rawId == null) {
            throw new NonRecoverableWorkflowException("Payload sem 'articleId' para finalizar publicação.");
        }
        UUID articleId = UUID.fromString(rawId.toString().trim());
        NewsArticle article = articleRepository.findById(articleId)
                .orElseThrow(() -> new NonRecoverableWorkflowException("Matéria não encontrada na etapa final: " + articleId));

        if (article.getNewsletterSentAt() == null) {
            article.setNewsletterSentAt(Instant.now());
            articleRepository.save(article);
        }

        Map<String, Object> state = execution.getStepState() != null
                ? new HashMap<>(execution.getStepState())
                : new HashMap<>();
        state.put("finalizedAt", Instant.now().toString());
        execution.setStepState(state);

        webSocketHandler.broadcastAfterCommit("news", "NEWSLETTER_DISPATCHED", articleId.toString(), article.isYouth());
        log.info("[Workflow][Step3] Publicação e disparo de newsletter finalizados para matéria '{}'.", article.getTitle());
    }
}
