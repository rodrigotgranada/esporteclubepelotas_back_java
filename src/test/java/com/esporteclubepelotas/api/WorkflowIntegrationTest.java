package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.observability.TraceContext;
import com.esporteclubepelotas.api.modules.auth.dto.LoginRequestDto;
import com.esporteclubepelotas.api.modules.news.dto.CreateNewsDto;
import com.esporteclubepelotas.api.modules.news.entity.NewsStatus;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import com.esporteclubepelotas.api.modules.news.repository.NewsCategoryRepository;
import com.esporteclubepelotas.api.modules.news.workflow.NewsDispatchEmailsStepHandler;
import com.esporteclubepelotas.api.modules.news.workflow.NewsFinalizePublicationStepHandler;
import com.esporteclubepelotas.api.modules.news.workflow.NewsPrepareAndSnapshotStepHandler;
import com.esporteclubepelotas.api.modules.news.workflow.NewsPublishWorkflowConstants;
import com.esporteclubepelotas.api.modules.newsletter.entity.NewsletterSubscriber;
import com.esporteclubepelotas.api.modules.newsletter.repository.NewsletterSubscriberRepository;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;
import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowStatus;
import com.esporteclubepelotas.api.modules.workflow.repository.WorkflowExecutionRepository;
import com.esporteclubepelotas.api.modules.workflow.worker.WorkflowPollingWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.workflow.worker-enabled=true",
        "app.workflow.initial-delay-ms=600000",
        "app.workflow.poll-interval-ms=600000"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NewsCategoryRepository categoryRepository;

    @Autowired
    private NewsArticleRepository articleRepository;

    @Autowired
    private NewsletterSubscriberRepository subscriberRepository;

    @Autowired
    private WorkflowExecutionRepository workflowRepository;

    @Autowired
    private WorkflowPollingWorker pollingWorker;

    @MockitoSpyBean
    private NewsPrepareAndSnapshotStepHandler step1Handler;

    @MockitoSpyBean
    private NewsDispatchEmailsStepHandler step2Handler;

    @MockitoSpyBean
    private NewsFinalizePublicationStepHandler step3Handler;

    @MockitoSpyBean
    private EmailService emailService;

    private String loginAs(String identifier, String password) throws Exception {
        LoginRequestDto dto = LoginRequestDto.builder()
                .cpf(identifier)
                .password(password)
                .build();
        MvcResult res = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.get("accessToken").asText();
    }

    @Test
    @DisplayName("Deve enfileirar Outbox com traceId, retomar STEP_2 após falha sem repetir STEP_1, mover para DLT ao esgotar e reprocessar via Admin")
    void shouldHandleOutboxRollbackResumeDeadLetterAndManualReprocess() throws Exception {
        clearInvocations(step1Handler, step2Handler, step3Handler, emailService);

        String email = "workflow.test." + System.currentTimeMillis() + "@ecpelotas.com.br";
        NewsletterSubscriber subscriber = subscriberRepository.save(NewsletterSubscriber.builder()
                .email(email)
                .name("Torcedor Resiliente")
                .active(true)
                .unsubscribeToken(UUID.randomUUID().toString())
                .build());

        String adminToken = loginAs("admin@esporteclubepelotas.com.br", "admin123");
        String userToken = loginAs("torcedor@esporteclubepelotas.com.br", "admin123");
        String categoryId = categoryRepository.findAll().get(0).getId().toString();

        CreateNewsDto createDto = CreateNewsDto.builder()
                .title("Lobo inaugura centro de treinamento")
                .subtitle("Nova estrutura reforça base e profissional.")
                .summary("Obra concluída na Boca do Lobo.")
                .category(categoryId)
                .content(Map.of("type", "doc", "content", List.of()))
                .status(NewsStatus.PUBLISHED)
                .sendNewsletter(true)
                .build();

        String customTraceId = "trace-e2e-pelotas-1908";
        MvcResult createResult = mockMvc.perform(post("/news/admin")
                        .header("Authorization", "Bearer " + adminToken)
                        .header(TraceContext.HEADER_TRACE_ID, customTraceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isCreated())
                .andExpect(header().string(TraceContext.HEADER_TRACE_ID, customTraceId))
                .andReturn();

        UUID articleId = UUID.fromString(
                objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText()
        );

        String businessKey = NewsPublishWorkflowConstants.businessKey(articleId);
        WorkflowExecution execution = workflowRepository.findByBusinessKey(businessKey).orElseThrow();
        assertThat(execution.getStatus()).isEqualTo(WorkflowStatus.PENDING);
        assertThat(execution.getCurrentStep()).isEqualTo(NewsPublishWorkflowConstants.STEP_1_PREPARE_AND_SNAPSHOT);
        assertThat(execution.getTraceId()).isEqualTo(customTraceId);

        // Limita maxAttempts = 2 para exercitar transição para DEAD_LETTER sem espera longa
        execution.setMaxAttempts(2);
        workflowRepository.save(execution);

        // Força falha transitória no envio de e-mail (STEP_2)
        doThrow(new ResourceAccessException("Resend API timeout"))
                .when(emailService).sendHtmlEmailSync(eq(email), anyString(), anyString());

        // Execução 1: STEP_1 conclui e comita checkpoint STEP_2; STEP_2 falha e vai para FAILED_RECOVERABLE
        pollingWorker.pollAndDispatch();
        Thread.sleep(600);

        WorkflowExecution afterAttempt1 = workflowRepository.findById(execution.getId()).orElseThrow();
        assertThat(afterAttempt1.getStatus()).isEqualTo(WorkflowStatus.FAILED_RECOVERABLE);
        assertThat(afterAttempt1.getCurrentStep()).isEqualTo(NewsPublishWorkflowConstants.STEP_2_DISPATCH_EMAILS);
        assertThat(afterAttempt1.getAttempts()).isEqualTo(1);
        assertThat(afterAttempt1.getLastError()).contains("Resend API timeout");

        // Força janela de retry vencida e dispara execução 2 -> esgota maxAttempts=2 -> DEAD_LETTER
        afterAttempt1.setNextRetryAt(Instant.now().minusSeconds(5));
        workflowRepository.save(afterAttempt1);

        pollingWorker.pollAndDispatch();
        Thread.sleep(600);

        WorkflowExecution deadLetter = workflowRepository.findById(execution.getId()).orElseThrow();
        assertThat(deadLetter.getStatus()).isEqualTo(WorkflowStatus.DEAD_LETTER);
        assertThat(deadLetter.getCurrentStep()).isEqualTo(NewsPublishWorkflowConstants.STEP_2_DISPATCH_EMAILS);
        assertThat(deadLetter.getAttempts()).isEqualTo(2);
        assertThat(deadLetter.getErrorStackTrace()).isNotBlank();

        // STEP_1 executou apenas UMA vez durante todo o ciclo de falhas!
        verify(step1Handler, times(1)).execute(any());
        verify(step2Handler, times(2)).execute(any());
        verify(step3Handler, never()).execute(any());

        // Segurança Admin: usuário comum não lista nem reprocessa DLT
        mockMvc.perform(get("/admin/workflows/dead-letter")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/workflows/dead-letter")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.businessKey == '" + businessKey + "')]").isNotEmpty());

        // Restaura envio bem-sucedido e aciona reprocessamento manual a partir do checkpoint STEP_2
        doNothing().when(emailService).sendHtmlEmailSync(eq(email), anyString(), anyString());

        mockMvc.perform(post("/admin/workflows/" + execution.getId() + "/reprocess")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.currentStep").value(NewsPublishWorkflowConstants.STEP_2_DISPATCH_EMAILS))
                .andExpect(jsonPath("$.attempts").value(0));

        pollingWorker.pollAndDispatch();
        Thread.sleep(600);

        WorkflowExecution completed = workflowRepository.findById(execution.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(WorkflowStatus.COMPLETED);
        assertThat(completed.getCurrentStep()).isEqualTo(NewsPublishWorkflowConstants.STEP_3_FINALIZE_PUBLICATION);
        assertThat(completed.getLastError()).isNull();

        // Prova idempotência do checkpoint: STEP_1 continua com apenas 1 execução, STEP_3 executou 1 vez!
        verify(step1Handler, times(1)).execute(any());
        verify(step2Handler, times(3)).execute(any());
        verify(step3Handler, times(1)).execute(any());

        // Limpeza
        workflowRepository.deleteById(execution.getId());
        articleRepository.deleteById(articleId);
        subscriberRepository.deleteById(subscriber.getId());
    }
}
