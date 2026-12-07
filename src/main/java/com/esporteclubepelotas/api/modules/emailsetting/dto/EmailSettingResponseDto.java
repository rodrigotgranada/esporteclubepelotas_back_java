package com.esporteclubepelotas.api.modules.emailsetting.dto;

import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpPresetType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class EmailSettingResponseDto {
    private boolean isConfigured;
    private boolean usingEnvFallback;
    private EmailProviderType provider;
    private String fromName;
    private String fromEmail;
    private String replyToEmail;
    private boolean hasResendApiKey;
    private String resendApiKeyMasked;
    private SmtpPresetType smtpPreset;
    private String smtpHost;
    private Integer smtpPort;
    private SmtpSecurityMode smtpSecurity;
    private String smtpUsername;
    private boolean hasSmtpPassword;
    private Instant updatedAt;
}
