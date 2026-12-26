package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.common.security.JwtTokenProvider;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.emailsetting.dto.TestEmailRequestDto;
import com.esporteclubepelotas.api.modules.emailsetting.entity.EmailSetting;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.repository.EmailDeliveryLogRepository;
import com.esporteclubepelotas.api.modules.emailsetting.repository.EmailSettingRepository;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.UpdateEmailTemplateDto;
import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class EmailLogsAndTemplatesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailSettingRepository emailSettingRepository;

    @Autowired
    private EmailDeliveryLogRepository emailDeliveryLogRepository;

    private String ownerToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        User owner = userRepository.findByEmail("admin@esporteclubepelotas.com.br")
                .orElseThrow();

        ownerToken = "Bearer " + jwtTokenProvider.generateAccessToken(UserPrincipal.builder()
                .id(owner.getId())
                .name("Owner Teste")
                .email(owner.getEmail())
                .cpf(owner.getCpf())
                .role("OWNER")
                .roles(List.of("OWNER"))
                .permissions(List.of("*"))
                .canAccessAdmin(true)
                .active(true)
                .tokenVersion(owner.getTokenVersion())
                .build());

        adminToken = "Bearer " + jwtTokenProvider.generateAccessToken(UserPrincipal.builder()
                .id(owner.getId())
                .name("Admin Teste")
                .email(owner.getEmail())
                .cpf(owner.getCpf())
                .role("ADMIN")
                .roles(List.of("ADMIN"))
                .permissions(List.of("settings.manage"))
                .canAccessAdmin(true)
                .active(true)
                .tokenVersion(owner.getTokenVersion())
                .build());

        EmailSetting setting = emailSettingRepository.findAll().stream().findFirst().orElseGet(EmailSetting::new);
        setting.setProvider(EmailProviderType.MOCK);
        emailSettingRepository.save(setting);
        emailDeliveryLogRepository.deleteAll();
    }

    @Test
    @DisplayName("RBAC: ADMIN nao-OWNER deve receber 403 nos endpoints de logs e templates de e-mail")
    void shouldDenyNonOwnerAccess() throws Exception {
        mockMvc.perform(get("/admin/email-settings/logs").header("Authorization", adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/email-templates").header("Authorization", adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Logs: Disparo de teste registra log mascarado em email_logs e retorna contadores via GET /logs")
    void shouldRecordAndListDeliveryLogs() throws Exception {
        TestEmailRequestDto testDto = new TestEmailRequestDto();
        testDto.setTargetEmail("torcedor.lobo@ecpelotas.com.br");

        mockMvc.perform(post("/admin/email-settings/test")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testDto)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/email-settings/logs")
                        .param("status", "MOCKED")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMocked").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items[0].templateType").value("TEST_EMAIL"))
                .andExpect(jsonPath("$.items[0].recipientMasked").value("to***@ecpelotas.com.br"))
                .andExpect(jsonPath("$.items[0].status").value("MOCKED"));
    }

    @Test
    @DisplayName("Templates: Deve listar 7 tipos, sanitizar XSS no preview, bloquear vermelho e salvar/resetar")
    void shouldManagePreviewSaveAndResetEmailTemplates() throws Exception {
        mockMvc.perform(get("/admin/email-templates").header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));

        UpdateEmailTemplateDto unsafeRedDraft = buildValidDraft();
        unsafeRedDraft.setHeaderBgColor("#ef4444");

        mockMvc.perform(post("/admin/email-templates/RESET_PASSWORD/preview")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unsafeRedDraft)))
                .andExpect(status().isBadRequest());

        UpdateEmailTemplateDto safeDraft = buildValidDraft();
        safeDraft.setBodyHtml("<p>Ola torcedor!</p><script>alert('xss')</script><p>Valido por {{validade_minutos}}m</p>");

        mockMvc.perform(post("/admin/email-templates/RESET_PASSWORD/preview")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(safeDraft)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("Recuperacao Pelotas"))
                .andExpect(jsonPath("$.html").value(not(containsString("<script>"))))
                .andExpect(jsonPath("$.html").value(containsString("Valido por 60m")));

        mockMvc.perform(put("/admin/email-templates/RESET_PASSWORD")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(safeDraft)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heading").value("Nova Senha do Lobo"));

        TestEmailRequestDto templateTest = new TestEmailRequestDto();
        templateTest.setTargetEmail("diretoria@ecpelotas.com.br");
        mockMvc.perform(post("/admin/email-templates/RESET_PASSWORD/test")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(templateTest)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/email-settings/logs").header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].templateType").value("RESET_PASSWORD"));

        mockMvc.perform(post("/admin/email-templates/RESET_PASSWORD/reset")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("Redefinição de Senha - E.C. Pelotas"));
    }

    private UpdateEmailTemplateDto buildValidDraft() {
        UpdateEmailTemplateDto dto = new UpdateEmailTemplateDto();
        dto.setSubject("Recuperacao Pelotas");
        dto.setPreheader("Preheader teste");
        dto.setHeaderBgColor("#0f2d59");
        dto.setAccentColor("#fbc02d");
        dto.setHeaderTitle("Esporte Clube Pelotas");
        dto.setHeaderSubtitle("Seguranca");
        dto.setHeading("Nova Senha do Lobo");
        dto.setBodyHtml("<p>Clique abaixo em ate {{validade_minutos}} minutos.</p>");
        dto.setCtaLabel("Alterar Senha");
        dto.setCtaUrlPlaceholder("{{link_redefinicao}}");
        dto.setFooterText("Esporte Clube Pelotas • Pelotas/RS");
        dto.setActive(true);
        return dto;
    }
}
