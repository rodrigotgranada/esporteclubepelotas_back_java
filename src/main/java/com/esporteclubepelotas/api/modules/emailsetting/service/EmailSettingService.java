package com.esporteclubepelotas.api.modules.emailsetting.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.security.SecretCryptoService;
import com.esporteclubepelotas.api.modules.emailsetting.dto.EmailSettingResponseDto;
import com.esporteclubepelotas.api.modules.emailsetting.dto.UpdateEmailSettingDto;
import com.esporteclubepelotas.api.modules.emailsetting.entity.EmailSetting;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpPresetType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import com.esporteclubepelotas.api.modules.emailsetting.repository.EmailSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailSettingService {

    private static final String DEFAULT_ID = "default";

    private final EmailSettingRepository repository;
    private final SecretCryptoService cryptoService;

    @Value("${resend.api-key:${RESEND_API_KEY:}}")
    private String envResendApiKey;

    @Value("${email.from:Esporte Clube Pelotas <atendimento@esporteclubepelotas.com.br>}")
    private String envEmailFrom;

    public record ResolvedEmailConfig(
            EmailProviderType provider,
            String fromName,
            String fromEmail,
            String replyToEmail,
            String resendApiKey,
            String smtpHost,
            int smtpPort,
            SmtpSecurityMode smtpSecurity,
            String smtpUsername,
            String smtpPassword,
            boolean envFallback
    ) {
        public String formattedFrom() {
            String cleanEmail = fromEmail != null ? fromEmail.trim() : "";
            String cleanName = fromName != null ? fromName.trim() : "";
            if (cleanName.isBlank()) {
                return cleanEmail;
            }
            return cleanName.replaceAll("[<>\\r\\n]", "") + " <" + cleanEmail + ">";
        }
    }

    @Transactional
    public EmailSettingResponseDto getSettings() {
        EmailSetting entity = getOrCreateEntity();
        return toResponseDto(entity);
    }

    @CacheEvict(value = "emailSettings", allEntries = true)
    @Transactional
    public EmailSettingResponseDto updateSettings(UpdateEmailSettingDto dto) {
        EmailSetting entity = getOrCreateEntity();

        entity.setProvider(dto.getProvider());
        entity.setFromName(dto.getFromName().trim());
        entity.setFromEmail(dto.getFromEmail().trim());
        entity.setReplyToEmail(
                dto.getReplyToEmail() != null && !dto.getReplyToEmail().isBlank()
                        ? dto.getReplyToEmail().trim()
                        : null
        );

        if (Boolean.TRUE.equals(dto.getClearResendApiKey())) {
            entity.setResendApiKeyEncrypted(null);
        }
        if (dto.getResendApiKey() != null && !dto.getResendApiKey().isBlank()) {
            entity.setResendApiKeyEncrypted(cryptoService.encrypt(dto.getResendApiKey()));
        }

        if (dto.getSmtpPreset() != null) {
            entity.setSmtpPreset(dto.getSmtpPreset());
        }
        applySmtpUpdates(entity, dto);

        if (Boolean.TRUE.equals(dto.getClearSmtpPassword())) {
            entity.setSmtpPasswordEncrypted(null);
        }
        if (dto.getSmtpPassword() != null && !dto.getSmtpPassword().isBlank()) {
            entity.setSmtpPasswordEncrypted(cryptoService.encrypt(dto.getSmtpPassword()));
        }

        validateProviderRequirements(entity);

        entity.setConfigured(true);
        EmailSetting saved = repository.save(entity);
        return toResponseDto(saved);
    }

    @Cacheable(value = "emailSettings", key = "'resolved'")
    @Transactional(readOnly = true)
    public ResolvedEmailConfig getResolvedConfig() {
        EmailSetting entity = repository.findById(DEFAULT_ID).orElse(null);

        if (entity != null && entity.isConfigured()) {
            return new ResolvedEmailConfig(
                    entity.getProvider(),
                    entity.getFromName(),
                    entity.getFromEmail(),
                    entity.getReplyToEmail(),
                    cryptoService.decryptOrNull(entity.getResendApiKeyEncrypted()),
                    entity.getSmtpHost(),
                    entity.getSmtpPort() != null ? entity.getSmtpPort() : 587,
                    entity.getSmtpSecurity() != null ? entity.getSmtpSecurity() : SmtpSecurityMode.STARTTLS,
                    entity.getSmtpUsername(),
                    cryptoService.decryptOrNull(entity.getSmtpPasswordEncrypted()),
                    false
            );
        }

        if (hasValidEnvResendKey()) {
            ParsedFrom parsed = parseEnvFrom(envEmailFrom);
            return new ResolvedEmailConfig(
                    EmailProviderType.RESEND,
                    parsed.name(),
                    parsed.email(),
                    null,
                    envResendApiKey.trim(),
                    null,
                    587,
                    SmtpSecurityMode.STARTTLS,
                    null,
                    null,
                    true
            );
        }

        return new ResolvedEmailConfig(
                EmailProviderType.MOCK,
                "Esporte Clube Pelotas",
                "atendimento@esporteclubepelotas.com.br",
                null,
                null,
                null,
                587,
                SmtpSecurityMode.STARTTLS,
                null,
                null,
                false
        );
    }

    private EmailSetting getOrCreateEntity() {
        return repository.findById(DEFAULT_ID).orElseGet(() -> repository.save(EmailSetting.builder()
                .id(DEFAULT_ID)
                .configured(false)
                .provider(EmailProviderType.RESEND)
                .smtpPreset(SmtpPresetType.MICROSOFT_365)
                .smtpHost("smtp.office365.com")
                .smtpPort(587)
                .smtpSecurity(SmtpSecurityMode.STARTTLS)
                .build()));
    }

    private void applySmtpUpdates(EmailSetting entity, UpdateEmailSettingDto dto) {
        SmtpPresetType preset = entity.getSmtpPreset() != null ? entity.getSmtpPreset() : SmtpPresetType.CUSTOM;
        if (preset == SmtpPresetType.MICROSOFT_365) {
            entity.setSmtpHost(nonBlankOrDefault(dto.getSmtpHost(), "smtp.office365.com"));
            entity.setSmtpPort(dto.getSmtpPort() != null ? dto.getSmtpPort() : 587);
            entity.setSmtpSecurity(dto.getSmtpSecurity() != null ? dto.getSmtpSecurity() : SmtpSecurityMode.STARTTLS);
        } else if (preset == SmtpPresetType.GMAIL) {
            entity.setSmtpHost(nonBlankOrDefault(dto.getSmtpHost(), "smtp.gmail.com"));
            entity.setSmtpPort(dto.getSmtpPort() != null ? dto.getSmtpPort() : 587);
            entity.setSmtpSecurity(dto.getSmtpSecurity() != null ? dto.getSmtpSecurity() : SmtpSecurityMode.STARTTLS);
        } else {
            if (dto.getSmtpHost() != null) {
                entity.setSmtpHost(dto.getSmtpHost().isBlank() ? null : dto.getSmtpHost().trim());
            }
            if (dto.getSmtpPort() != null) {
                entity.setSmtpPort(dto.getSmtpPort());
            }
            if (dto.getSmtpSecurity() != null) {
                entity.setSmtpSecurity(dto.getSmtpSecurity());
            }
        }

        if (dto.getSmtpUsername() != null) {
            entity.setSmtpUsername(dto.getSmtpUsername().isBlank() ? null : dto.getSmtpUsername().trim());
        }
    }

    private void validateProviderRequirements(EmailSetting entity) {
        if (entity.getProvider() == EmailProviderType.RESEND) {
            String plainKey = cryptoService.decryptOrNull(entity.getResendApiKeyEncrypted());
            if (plainKey == null || plainKey.isBlank()) {
                throw new BusinessException("Informe a API Key do Resend para ativar este provedor.", HttpStatus.BAD_REQUEST);
            }
        } else if (entity.getProvider() == EmailProviderType.SMTP) {
            if (entity.getSmtpHost() == null || entity.getSmtpHost().isBlank()) {
                throw new BusinessException("Informe o servidor (Host SMTP).", HttpStatus.BAD_REQUEST);
            }
            if (entity.getSmtpPort() == null || entity.getSmtpPort() < 1 || entity.getSmtpPort() > 65535) {
                throw new BusinessException("Informe uma porta SMTP válida.", HttpStatus.BAD_REQUEST);
            }
            if (entity.getSmtpUsername() == null || entity.getSmtpUsername().isBlank()) {
                throw new BusinessException("Informe o usuário/login SMTP.", HttpStatus.BAD_REQUEST);
            }
            String plainPwd = cryptoService.decryptOrNull(entity.getSmtpPasswordEncrypted());
            if (plainPwd == null || plainPwd.isBlank()) {
                throw new BusinessException("Informe a senha / App Password do servidor SMTP.", HttpStatus.BAD_REQUEST);
            }
        }
    }

    private EmailSettingResponseDto toResponseDto(EmailSetting entity) {
        String plainResend = cryptoService.decryptOrNull(entity.getResendApiKeyEncrypted());
        String plainSmtpPwd = cryptoService.decryptOrNull(entity.getSmtpPasswordEncrypted());
        boolean usingEnvFallback = !entity.isConfigured() && hasValidEnvResendKey();
        ParsedFrom envFrom = usingEnvFallback ? parseEnvFrom(envEmailFrom) : null;

        return EmailSettingResponseDto.builder()
                .isConfigured(entity.isConfigured())
                .usingEnvFallback(usingEnvFallback)
                .provider(entity.isConfigured()
                        ? entity.getProvider()
                        : (usingEnvFallback ? EmailProviderType.RESEND : EmailProviderType.MOCK))
                .fromName(envFrom != null ? envFrom.name() : entity.getFromName())
                .fromEmail(envFrom != null ? envFrom.email() : entity.getFromEmail())
                .replyToEmail(entity.getReplyToEmail())
                .hasResendApiKey(plainResend != null && !plainResend.isBlank())
                .resendApiKeyMasked(cryptoService.maskSecret(plainResend))
                .smtpPreset(entity.getSmtpPreset())
                .smtpHost(entity.getSmtpHost())
                .smtpPort(entity.getSmtpPort())
                .smtpSecurity(entity.getSmtpSecurity())
                .smtpUsername(entity.getSmtpUsername())
                .hasSmtpPassword(plainSmtpPwd != null && !plainSmtpPwd.isBlank())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private boolean hasValidEnvResendKey() {
        return envResendApiKey != null && !envResendApiKey.isBlank() && !envResendApiKey.trim().startsWith("mock");
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }

    private record ParsedFrom(String name, String email) {}

    private ParsedFrom parseEnvFrom(String rawFrom) {
        if (rawFrom == null || rawFrom.isBlank()) {
            return new ParsedFrom("Esporte Clube Pelotas", "atendimento@esporteclubepelotas.com.br");
        }
        String trimmed = rawFrom.trim();
        int lt = trimmed.indexOf('<');
        int gt = trimmed.indexOf('>');
        if (lt >= 0 && gt > lt) {
            String name = trimmed.substring(0, lt).trim().replaceAll("^\"|\"$", "");
            String email = trimmed.substring(lt + 1, gt).trim();
            return new ParsedFrom(name.isBlank() ? "Esporte Clube Pelotas" : name, email);
        }
        return new ParsedFrom("Esporte Clube Pelotas", trimmed);
    }
}
