package com.esporteclubepelotas.api.modules.emailtemplate.controller;

import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.emailsetting.dto.TestEmailRequestDto;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.EmailTemplateDto;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.EmailTemplatePreviewResponseDto;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.UpdateEmailTemplateDto;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateRenderer.RenderedEmail;
import com.esporteclubepelotas.api.modules.emailtemplate.service.EmailTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/email-templates")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("@rbac.hasAnyRole(authentication, 'OWNER')")
@Tag(name = "Email Templates (OWNER)", description = "Estúdio visual e preview em tempo real de templates de e-mail transacionais")
public class EmailTemplateController {

    private final EmailTemplateService emailTemplateService;
    private final EmailService emailService;

    @GetMapping
    @Operation(summary = "Lista todos os templates de e-mail cadastrados (OWNER)")
    public ResponseEntity<List<EmailTemplateDto>> listTemplates() {
        return ResponseEntity.ok(emailTemplateService.listAll());
    }

    @GetMapping("/{key}")
    @Operation(summary = "Consulta detalhes de um template específico por chave (OWNER)")
    public ResponseEntity<EmailTemplateDto> getTemplate(@PathVariable String key) {
        return ResponseEntity.ok(emailTemplateService.getByKey(key));
    }

    @PutMapping("/{key}")
    @AuditLog(module = "EMAIL_TEMPLATES", action = "UPDATE_EMAIL_TEMPLATE", description = "Edição da arte/texto de template de e-mail")
    @Operation(summary = "Salva alterações visuais e textuais de um template de e-mail (OWNER)")
    public ResponseEntity<EmailTemplateDto> updateTemplate(
            @PathVariable String key,
            @Valid @RequestBody UpdateEmailTemplateDto dto
    ) {
        return ResponseEntity.ok(emailTemplateService.updateTemplate(key, dto));
    }

    @PostMapping("/{key}/reset")
    @AuditLog(module = "EMAIL_TEMPLATES", action = "RESET_EMAIL_TEMPLATE", description = "Restauração de template de e-mail para padrão")
    @Operation(summary = "Restaura um template para o layout e textos padrão do clube (OWNER)")
    public ResponseEntity<EmailTemplateDto> resetTemplate(@PathVariable String key) {
        return ResponseEntity.ok(emailTemplateService.resetTemplate(key));
    }

    @PostMapping("/{key}/preview")
    @Operation(summary = "Renderiza preview HTML sanitizado a partir de um rascunho não salvo (OWNER)")
    public ResponseEntity<EmailTemplatePreviewResponseDto> previewTemplate(
            @PathVariable String key,
            @Valid @RequestBody UpdateEmailTemplateDto draft
    ) {
        return ResponseEntity.ok(emailTemplateService.previewDraft(key, draft));
    }

    @PostMapping("/{key}/test")
    @AuditLog(module = "EMAIL_TEMPLATES", action = "SEND_TEMPLATE_TEST_EMAIL", description = "Disparo de teste de template de e-mail")
    @Operation(summary = "Dispara um e-mail real de teste com os dados de exemplo do template (OWNER)")
    public ResponseEntity<Map<String, String>> sendTemplateTest(
            @PathVariable String key,
            @Valid @RequestBody TestEmailRequestDto dto
    ) {
        RenderedEmail rendered = emailTemplateService.renderSampleForTest(key);
        emailService.sendHtmlEmailSync(
                key,
                dto.getTargetEmail().trim(),
                "[Teste] " + rendered.subject(),
                rendered.html()
        );
        return ResponseEntity.ok(Map.of(
                "message", "Teste do template " + key + " enviado para " + dto.getTargetEmail().trim()
        ));
    }

    @PostMapping(value = "/upload-banner", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog(module = "EMAIL_TEMPLATES", action = "UPLOAD_EMAIL_TEMPLATE_BANNER", description = "Upload de banner/imagem para template de e-mail")
    @Operation(summary = "Faz upload de imagem de cabeçalho/banner para templates de e-mail (OWNER)")
    public ResponseEntity<Map<String, String>> uploadBanner(
            @RequestParam(value = "file", required = false) MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Arquivo de imagem obrigatório (parâmetro 'file').", HttpStatus.BAD_REQUEST);
        }
        String url = emailTemplateService.uploadBanner(file);
        return ResponseEntity.ok(Map.of("url", url));
    }
}
