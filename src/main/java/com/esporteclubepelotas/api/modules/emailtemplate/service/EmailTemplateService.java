package com.esporteclubepelotas.api.modules.emailtemplate.service;

import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.EmailTemplateDto;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.EmailTemplatePreviewResponseDto;
import com.esporteclubepelotas.api.modules.emailtemplate.dto.UpdateEmailTemplateDto;
import com.esporteclubepelotas.api.modules.emailtemplate.entity.EmailTemplate;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateDefaults;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateDefaults.TemplateSpec;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateRenderer;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateRenderer.RenderedEmail;
import com.esporteclubepelotas.api.modules.emailtemplate.repository.EmailTemplateRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailTemplateService {

    private final EmailTemplateRepository repository;
    private final StorageService storageService;
    private final ObjectMapper objectMapper;

    @Transactional
    public List<EmailTemplateDto> listAll() {
        ensureSeeded();
        return repository.findAllByOrderByTemplateKeyAsc().stream()
                .map(this::toDto)
                .toList();
    }

    private void ensureSeeded() {
        List<EmailTemplate> existing = repository.findAll();
        if (existing.size() >= EmailTemplateDefaults.allSpecs().size()) {
            return;
        }
        java.util.Set<String> presentKeys = existing.stream()
                .map(EmailTemplate::getTemplateKey)
                .collect(java.util.stream.Collectors.toSet());
        for (TemplateSpec spec : EmailTemplateDefaults.allSpecs()) {
            if (!presentKeys.contains(spec.key())) {
                repository.save(EmailTemplateDefaults.toNewEntity(spec));
            }
        }
    }

    @Transactional(readOnly = true)
    public EmailTemplateDto getByKey(String rawKey) {
        EmailTemplate template = resolveOrFallbackEntity(normalizeKey(rawKey));
        return toDto(template);
    }

    @Transactional
    public EmailTemplateDto updateTemplate(String rawKey, UpdateEmailTemplateDto dto) {
        String key = normalizeKey(rawKey);
        EmailTemplate entity = resolveExistingForWrite(key);

        entity.setSubject(dto.getSubject().trim());
        entity.setPreheader(trimNullable(dto.getPreheader()));
        entity.setHeaderBgColor(EmailTemplateRenderer.validateNonRedHex(dto.getHeaderBgColor(), "Cor do cabeçalho"));
        entity.setAccentColor(EmailTemplateRenderer.validateNonRedHex(dto.getAccentColor(), "Cor de destaque"));
        entity.setHeaderTitle(dto.getHeaderTitle().trim());
        entity.setHeaderSubtitle(trimNullable(dto.getHeaderSubtitle()));
        entity.setLogoUrl(MediaUploadSanitizer.sanitizeNullableUrl(dto.getLogoUrl()));
        entity.setBannerUrl(MediaUploadSanitizer.sanitizeNullableUrl(dto.getBannerUrl()));
        entity.setHeading(dto.getHeading().trim());
        entity.setBodyHtml(EmailTemplateRenderer.sanitizeBodyHtml(dto.getBodyHtml()));
        entity.setCtaLabel(trimNullable(dto.getCtaLabel()));
        entity.setCtaUrlPlaceholder(trimNullable(dto.getCtaUrlPlaceholder()));
        entity.setFooterText(trimNullable(dto.getFooterText()));
        entity.setActive(dto.isActive());

        return toDto(repository.save(entity));
    }

    @Transactional
    public EmailTemplateDto resetTemplate(String rawKey) {
        String key = normalizeKey(rawKey);
        TemplateSpec spec = EmailTemplateDefaults.getSpec(key);
        if (spec == null) {
            throw new ResourceNotFoundException("Template de e-mail não encontrado: " + key);
        }

        EmailTemplate entity = repository.findByTemplateKey(key)
                .orElseGet(() -> EmailTemplateDefaults.toNewEntity(spec));
        EmailTemplate reset = EmailTemplateDefaults.toNewEntity(spec);
        entity.setName(reset.getName());
        entity.setDescription(reset.getDescription());
        entity.setSubject(reset.getSubject());
        entity.setPreheader(reset.getPreheader());
        entity.setHeaderBgColor(reset.getHeaderBgColor());
        entity.setAccentColor(reset.getAccentColor());
        entity.setHeaderTitle(reset.getHeaderTitle());
        entity.setHeaderSubtitle(reset.getHeaderSubtitle());
        entity.setLogoUrl(null);
        entity.setBannerUrl(null);
        entity.setHeading(reset.getHeading());
        entity.setBodyHtml(reset.getBodyHtml());
        entity.setCtaLabel(reset.getCtaLabel());
        entity.setCtaUrlPlaceholder(reset.getCtaUrlPlaceholder());
        entity.setFooterText(reset.getFooterText());
        entity.setAvailableVariables(reset.getAvailableVariables());
        entity.setActive(true);

        return toDto(repository.save(entity));
    }

    @Transactional(readOnly = true)
    public EmailTemplatePreviewResponseDto previewDraft(String rawKey, UpdateEmailTemplateDto draft) {
        String key = normalizeKey(rawKey);
        TemplateSpec spec = EmailTemplateDefaults.getSpec(key);
        if (spec == null) {
            throw new ResourceNotFoundException("Template de e-mail não encontrado: " + key);
        }

        EmailTemplate virtual = EmailTemplate.builder()
                .templateKey(key)
                .subject(draft.getSubject().trim())
                .preheader(trimNullable(draft.getPreheader()))
                .headerBgColor(EmailTemplateRenderer.validateNonRedHex(draft.getHeaderBgColor(), "Cor do cabeçalho"))
                .accentColor(EmailTemplateRenderer.validateNonRedHex(draft.getAccentColor(), "Cor de destaque"))
                .headerTitle(draft.getHeaderTitle().trim())
                .headerSubtitle(trimNullable(draft.getHeaderSubtitle()))
                .logoUrl(MediaUploadSanitizer.sanitizeNullableUrl(draft.getLogoUrl()))
                .bannerUrl(MediaUploadSanitizer.sanitizeNullableUrl(draft.getBannerUrl()))
                .heading(draft.getHeading().trim())
                .bodyHtml(EmailTemplateRenderer.sanitizeBodyHtml(draft.getBodyHtml()))
                .ctaLabel(trimNullable(draft.getCtaLabel()))
                .ctaUrlPlaceholder(trimNullable(draft.getCtaUrlPlaceholder()))
                .footerText(trimNullable(draft.getFooterText()))
                .active(draft.isActive())
                .build();

        String sampleUnsubscribe = spec.sampleVariables().get("link_descadastro");
        RenderedEmail rendered = EmailTemplateRenderer.render(virtual, spec.sampleVariables(), sampleUnsubscribe);

        return EmailTemplatePreviewResponseDto.builder()
                .templateKey(key)
                .subject(rendered.subject())
                .html(rendered.html())
                .build();
    }

    @Transactional(readOnly = true)
    public RenderedEmail renderTemplate(String templateKey, Map<String, String> variables, String unsubscribeUrl) {
        String key = normalizeKey(templateKey);
        EmailTemplate entity = resolveOrFallbackEntity(key);
        if (!entity.isActive()) {
            TemplateSpec spec = EmailTemplateDefaults.getSpec(key);
            if (spec != null) {
                entity = EmailTemplateDefaults.toNewEntity(spec);
            }
        }
        return EmailTemplateRenderer.render(entity, variables, unsubscribeUrl);
    }

    @Transactional(readOnly = true)
    public RenderedEmail renderSampleForTest(String rawKey) {
        String key = normalizeKey(rawKey);
        TemplateSpec spec = EmailTemplateDefaults.getSpec(key);
        if (spec == null) {
            throw new ResourceNotFoundException("Template de e-mail não encontrado: " + key);
        }
        EmailTemplate entity = resolveOrFallbackEntity(key);
        return EmailTemplateRenderer.render(
                entity,
                spec.sampleVariables(),
                spec.sampleVariables().get("link_descadastro")
        );
    }

    public String uploadBanner(MultipartFile file) {
        return MediaUploadSanitizer.uploadAndVerify(
                file,
                "email-templates",
                "banner-" + System.currentTimeMillis() + ".jpg",
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar a imagem do template de e-mail."
        );
    }

    private EmailTemplate resolveExistingForWrite(String key) {
        TemplateSpec spec = EmailTemplateDefaults.getSpec(key);
        if (spec == null) {
            throw new ResourceNotFoundException("Template de e-mail não encontrado: " + key);
        }
        return repository.findByTemplateKey(key)
                .orElseGet(() -> repository.save(EmailTemplateDefaults.toNewEntity(spec)));
    }

    private EmailTemplate resolveOrFallbackEntity(String key) {
        return repository.findByTemplateKey(key).orElseGet(() -> {
            TemplateSpec spec = EmailTemplateDefaults.getSpec(key);
            if (spec == null) {
                throw new ResourceNotFoundException("Template de e-mail não encontrado: " + key);
            }
            return EmailTemplateDefaults.toNewEntity(spec);
        });
    }

    private EmailTemplateDto toDto(EmailTemplate entity) {
        return EmailTemplateDto.builder()
                .id(entity.getId() != null ? entity.getId().toString() : entity.getTemplateKey())
                .templateKey(entity.getTemplateKey())
                .name(entity.getName())
                .description(entity.getDescription())
                .subject(entity.getSubject())
                .preheader(entity.getPreheader())
                .headerBgColor(entity.getHeaderBgColor())
                .accentColor(entity.getAccentColor())
                .headerTitle(entity.getHeaderTitle())
                .headerSubtitle(entity.getHeaderSubtitle())
                .logoUrl(entity.getLogoUrl())
                .bannerUrl(entity.getBannerUrl())
                .heading(entity.getHeading())
                .bodyHtml(entity.getBodyHtml())
                .ctaLabel(entity.getCtaLabel())
                .ctaUrlPlaceholder(entity.getCtaUrlPlaceholder())
                .footerText(entity.getFooterText())
                .availableVariables(parseVariables(entity.getAvailableVariables()))
                .active(entity.isActive())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private List<String> parseVariables(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            log.debug("Falha ao ler lista de variáveis do template: {}", ex.getMessage());
            return List.of();
        }
    }

    private static String normalizeKey(String rawKey) {
        return rawKey != null ? rawKey.trim().toUpperCase(Locale.ROOT) : "";
    }

    private static String trimNullable(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
