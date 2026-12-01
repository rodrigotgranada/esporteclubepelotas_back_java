package com.esporteclubepelotas.api.modules.news.workflow;

import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.email.EmailTemplateHelper;
import com.esporteclubepelotas.api.modules.newsletter.service.NewsletterService;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.exception.NonRecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.exception.RecoverableWorkflowException;
import com.esporteclubepelotas.api.modules.workflow.handler.WorkflowStepHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class NewsDispatchEmailsStepHandler implements WorkflowStepHandler {

    private final EmailService emailService;
    private final NewsletterService newsletterService;

    @Value("${frontend.url:https://esporte-clube-pelotas-dev.vercel.app}")
    private String frontendUrl;

    @Value("${app.newsletter.dispatch-delay-ms:550}")
    private long dispatchDelayMs;

    @Override
    public String workflowType() {
        return NewsPublishWorkflowConstants.WORKFLOW_TYPE;
    }

    @Override
    public String stepName() {
        return NewsPublishWorkflowConstants.STEP_2_DISPATCH_EMAILS;
    }

    @Override
    public String nextStep() {
        return NewsPublishWorkflowConstants.STEP_3_FINALIZE_PUBLICATION;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void execute(WorkflowExecution execution) {
        Map<String, Object> state = execution.getStepState() != null
                ? new HashMap<>(execution.getStepState())
                : new HashMap<>();

        Object rawSnapshot = state.get("articleSnapshot");
        if (!(rawSnapshot instanceof Map<?, ?> snapshotMap)) {
            throw new NonRecoverableWorkflowException("Snapshot editorial ausente em stepState para STEP_2.");
        }

        String title = asString(snapshotMap.get("title"));
        String subtitle = asNullableString(snapshotMap.get("subtitle"));
        String summary = asNullableString(snapshotMap.get("summary"));
        String categoryName = asNullableString(snapshotMap.get("categoryName"));
        String coverImage = asNullableString(snapshotMap.get("coverImage"));
        String slug = asString(snapshotMap.get("slug"));

        List<Map<String, Object>> recipients = state.get("recipients") instanceof List<?> rawList
                ? (List<Map<String, Object>>) rawList
                : List.of();

        Set<String> delivered = new LinkedHashSet<>();
        if (state.get("deliveredEmails") instanceof List<?> rawDelivered) {
            for (Object entry : rawDelivered) {
                if (entry != null) {
                    delivered.add(entry.toString());
                }
            }
        }

        String subject = "📰 E.C. Pelotas: " + title;
        int sentNow = 0;

        for (int i = 0; i < recipients.size(); i++) {
            Map<String, Object> recipient = recipients.get(i);
            String email = asString(recipient.get("email"));
            if (email.isBlank() || delivered.contains(email)) {
                continue;
            }

            String token = asString(recipient.get("unsubscribeToken"));
            String unsubscribeUrl = newsletterService.buildUnsubscribeUrl(token);
            String html = EmailTemplateHelper.getNewsNewsletterEmail(
                    title,
                    subtitle,
                    summary,
                    categoryName,
                    coverImage,
                    slug,
                    frontendUrl,
                    unsubscribeUrl
            );

            emailService.sendHtmlEmailSync(email, subject, html);
            delivered.add(email);
            sentNow++;

            if (dispatchDelayMs > 0 && i < recipients.size() - 1) {
                pauseBetweenSends();
            }
        }

        state.put("deliveredEmails", new ArrayList<>(delivered));
        state.put("dispatchedCount", delivered.size());
        state.put("dispatchedAt", Instant.now().toString());
        execution.setStepState(state);

        log.info("[Workflow][Step2] E-mails enviados nesta execução: {} (total entregue: {}).",
                sentNow, delivered.size());
    }

    private void pauseBetweenSends() {
        try {
            Thread.sleep(dispatchDelayMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RecoverableWorkflowException("Execução interrompida durante pacing de envio.", ie);
        }
    }

    private String asString(Object value) {
        return value != null ? value.toString() : "";
    }

    private String asNullableString(Object value) {
        if (value == null) return null;
        String str = value.toString();
        return str.isBlank() ? null : str;
    }
}
