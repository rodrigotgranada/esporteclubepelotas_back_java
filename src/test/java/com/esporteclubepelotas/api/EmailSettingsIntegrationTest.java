package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.common.security.JwtTokenProvider;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.emailsetting.dto.TestEmailRequestDto;
import com.esporteclubepelotas.api.modules.emailsetting.dto.UpdateEmailSettingDto;
import com.esporteclubepelotas.api.modules.emailsetting.entity.EmailSetting;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpPresetType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import com.esporteclubepelotas.api.modules.emailsetting.repository.EmailSettingRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class EmailSettingsIntegrationTest {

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

    private String ownerToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        User owner = userRepository.findByEmail("admin@esporteclubepelotas.com.br")
                .orElseThrow();
        UserPrincipal ownerPrincipal = UserPrincipal.builder()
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
                .build();
        ownerToken = "Bearer " + jwtTokenProvider.generateAccessToken(ownerPrincipal);

        UserPrincipal nonOwnerAdmin = UserPrincipal.builder()
                .id(owner.getId())
                .name("Admin Teste")
                .email(owner.getEmail())
                .cpf(owner.getCpf())
                .role("ADMIN")
                .roles(List.of("ADMIN"))
                .permissions(List.of("settings.manage", "settings.update"))
                .canAccessAdmin(true)
                .active(true)
                .tokenVersion(owner.getTokenVersion())
                .build();
        adminToken = "Bearer " + jwtTokenProvider.generateAccessToken(nonOwnerAdmin);
    }

    @Test
    @DisplayName("Apenas OWNER deve conseguir ler, alterar e testar configurações de e-mail")
    void shouldRestrictEmailSettingsToOwnerOnly() throws Exception {
        mockMvc.perform(get("/admin/email-settings"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/admin/email-settings")
                        .header("Authorization", adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/admin/email-settings")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateEmailSettingDto.builder()
                                .provider(EmailProviderType.MOCK)
                                .fromName("EC Pelotas")
                                .fromEmail("contato@ecpelotas.com.br")
                                .build())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/email-settings/test")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TestEmailRequestDto("teste@ecpelotas.com.br"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("OWNER deve salvar Resend e SMTP criptografados preservando chaves separadas e validar campos")
    void shouldPersistEncryptedSecretsAndValidateProviderSwitching() throws Exception {
        // Resend sem chave deve falhar com 400
        mockMvc.perform(put("/admin/email-settings")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateEmailSettingDto.builder()
                                .provider(EmailProviderType.RESEND)
                                .fromName("Esporte Clube Pelotas")
                                .fromEmail("no-reply@ecpelotas.com.br")
                                .clearResendApiKey(true)
                                .build())))
                .andExpect(status().isBadRequest());

        // Salvar Resend com chave válida
        mockMvc.perform(put("/admin/email-settings")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateEmailSettingDto.builder()
                                .provider(EmailProviderType.RESEND)
                                .fromName("Esporte Clube Pelotas")
                                .fromEmail("no-reply@ecpelotas.com.br")
                                .replyToEmail("contato@ecpelotas.com.br")
                                .resendApiKey("re_secret_key_123456")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("RESEND"))
                .andExpect(jsonPath("$.hasResendApiKey").value(true))
                .andExpect(jsonPath("$.resendApiKeyMasked").value("re_••••••456"))
                .andExpect(jsonPath("$.configured").value(true));

        EmailSetting stored = emailSettingRepository.findById("default").orElseThrow();
        assertThat(stored.getResendApiKeyEncrypted()).startsWith("enc:v1:");
        assertThat(stored.getResendApiKeyEncrypted()).doesNotContain("re_secret_key_123456");

        // Trocar para SMTP Microsoft 365 sem senha deve falhar
        mockMvc.perform(put("/admin/email-settings")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateEmailSettingDto.builder()
                                .provider(EmailProviderType.SMTP)
                                .fromName("Esporte Clube Pelotas")
                                .fromEmail("contato@ecpelotas.com.br")
                                .smtpPreset(SmtpPresetType.MICROSOFT_365)
                                .smtpUsername("contato@ecpelotas.com.br")
                                .clearSmtpPassword(true)
                                .build())))
                .andExpect(status().isBadRequest());

        // Salvar SMTP Microsoft 365 completo e testar preservacao da key Resend
        mockMvc.perform(put("/admin/email-settings")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateEmailSettingDto.builder()
                                .provider(EmailProviderType.SMTP)
                                .fromName("Esporte Clube Pelotas")
                                .fromEmail("contato@ecpelotas.com.br")
                                .smtpPreset(SmtpPresetType.MICROSOFT_365)
                                .smtpHost("smtp.office365.com")
                                .smtpPort(587)
                                .smtpSecurity(SmtpSecurityMode.STARTTLS)
                                .smtpUsername("contato@ecpelotas.com.br")
                                .smtpPassword("app-password-ms-365")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("SMTP"))
                .andExpect(jsonPath("$.smtpPreset").value("MICROSOFT_365"))
                .andExpect(jsonPath("$.smtpHost").value("smtp.office365.com"))
                .andExpect(jsonPath("$.smtpPort").value(587))
                .andExpect(jsonPath("$.hasSmtpPassword").value(true))
                .andExpect(jsonPath("$.hasResendApiKey").value(true));

        // Voltar para MOCK e disparar e-mail de teste com sucesso
        mockMvc.perform(put("/admin/email-settings")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateEmailSettingDto.builder()
                                .provider(EmailProviderType.MOCK)
                                .fromName("Esporte Clube Pelotas")
                                .fromEmail("contato@ecpelotas.com.br")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("MOCK"));

        mockMvc.perform(post("/admin/email-settings/test")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TestEmailRequestDto("torcedor@ecpelotas.com.br"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("Falha de decriptação após rotação de segredo não deve quebrar GET /admin/email-settings")
    void shouldRecoverGracefullyWhenCiphertextCannotBeDecrypted() throws Exception {
        EmailSetting broken = emailSettingRepository.findById("default").orElseThrow();
        broken.setConfigured(true);
        broken.setProvider(EmailProviderType.RESEND);
        broken.setResendApiKeyEncrypted("enc:v1:invalid-base64-rotated-key");
        broken.setSmtpPasswordEncrypted("enc:v1:invalid-base64-rotated-pwd");
        emailSettingRepository.save(broken);

        mockMvc.perform(get("/admin/email-settings")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasResendApiKey").value(false))
                .andExpect(jsonPath("$.hasSmtpPassword").value(false));
    }
}
