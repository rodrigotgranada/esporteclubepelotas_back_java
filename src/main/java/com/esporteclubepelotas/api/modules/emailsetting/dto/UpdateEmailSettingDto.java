package com.esporteclubepelotas.api.modules.emailsetting.dto;

import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpPresetType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateEmailSettingDto {

    @NotNull(message = "Selecione o provedor de disparo de e-mails.")
    private EmailProviderType provider;

    @NotBlank(message = "Informe o nome do remetente.")
    @Size(max = 150, message = "O nome do remetente deve ter no máximo 150 caracteres.")
    private String fromName;

    @NotBlank(message = "Informe o e-mail remetente.")
    @Email(message = "Informe um e-mail remetente válido.")
    @Size(max = 200)
    private String fromEmail;

    @Email(message = "Informe um e-mail de resposta (Reply-To) válido.")
    @Size(max = 200)
    private String replyToEmail;

    @Size(max = 300)
    private String resendApiKey;

    private Boolean clearResendApiKey;

    private SmtpPresetType smtpPreset;

    @Size(max = 200)
    private String smtpHost;

    @Min(value = 1, message = "A porta SMTP deve estar entre 1 e 65535.")
    @Max(value = 65535, message = "A porta SMTP deve estar entre 1 e 65535.")
    private Integer smtpPort;

    private SmtpSecurityMode smtpSecurity;

    @Size(max = 200)
    private String smtpUsername;

    @Size(max = 300)
    private String smtpPassword;

    private Boolean clearSmtpPassword;
}
