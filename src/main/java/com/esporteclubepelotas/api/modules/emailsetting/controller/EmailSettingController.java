package com.esporteclubepelotas.api.modules.emailsetting.controller;

import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.email.EmailTemplateHelper;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.emailsetting.dto.EmailDeliveryLogsResponseDto;
import com.esporteclubepelotas.api.modules.emailsetting.dto.EmailSettingResponseDto;
import com.esporteclubepelotas.api.modules.emailsetting.dto.TestEmailRequestDto;
import com.esporteclubepelotas.api.modules.emailsetting.dto.UpdateEmailSettingDto;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailDeliveryLogService;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/admin/email-settings")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("@rbac.hasAnyRole(authentication, 'OWNER')")
@Tag(name = "Email Settings (OWNER)", description = "Configuração dinâmica de provedores e credenciais de e-mail do clube")
public class EmailSettingController {

    private final EmailSettingService emailSettingService;
    private final EmailDeliveryLogService emailDeliveryLogService;
    private final EmailService emailService;

    @GetMapping
    @Operation(summary = "Consulta as configurações mascaradas de disparo de e-mail (OWNER)")
    public ResponseEntity<EmailSettingResponseDto> getEmailSettings() {
        return ResponseEntity.ok(emailSettingService.getSettings());
    }

    @GetMapping("/logs")
    @Operation(summary = "Consulta o histórico de disparos de e-mail com paginação e filtro de status (OWNER)")
    public ResponseEntity<EmailDeliveryLogsResponseDto> getDeliveryLogs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int limit,
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(emailDeliveryLogService.listLogs(page, limit, status));
    }

    @PutMapping
    @AuditLog(module = "EMAIL_SETTINGS", action = "UPDATE_EMAIL_SETTINGS", description = "Atualização do provedor/credenciais de e-mail")
    @Operation(summary = "Salva e criptografa provedor e credenciais de disparo de e-mail (OWNER)")
    public ResponseEntity<EmailSettingResponseDto> updateEmailSettings(
            @Valid @RequestBody UpdateEmailSettingDto dto
    ) {
        return ResponseEntity.ok(emailSettingService.updateSettings(dto));
    }

    @PostMapping("/test")
    @AuditLog(module = "EMAIL_SETTINGS", action = "TEST_EMAIL_DELIVERY", description = "Disparo de e-mail de teste")
    @Operation(summary = "Dispara um e-mail de teste síncrono usando a configuração ativa (OWNER)")
    public ResponseEntity<Map<String, String>> sendTestEmail(
            @Valid @RequestBody TestEmailRequestDto dto
    ) {
        String html = EmailTemplateHelper.getVerificationEmail("190800", false);
        emailService.sendHtmlEmailSync(
                "TEST_EMAIL",
                dto.getTargetEmail().trim(),
                "Teste de Configuração de E-mail — Esporte Clube Pelotas",
                html
        );
        return ResponseEntity.ok(Map.of(
                "message", "E-mail de teste processado com sucesso para " + dto.getTargetEmail().trim()
        ));
    }
}
