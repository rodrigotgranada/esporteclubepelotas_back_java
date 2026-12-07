package com.esporteclubepelotas.api.modules.emailsetting.entity;

import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpPresetType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "email_settings", schema = "public")
public class EmailSetting {

    @Id
    @Column(length = 36)
    @Builder.Default
    private String id = "default";

    @Column(name = "is_configured", nullable = false)
    @Builder.Default
    private boolean configured = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EmailProviderType provider = EmailProviderType.RESEND;

    @Column(name = "from_name", nullable = false, length = 150)
    @Builder.Default
    private String fromName = "Esporte Clube Pelotas";

    @Column(name = "from_email", nullable = false, length = 200)
    @Builder.Default
    private String fromEmail = "atendimento@esporteclubepelotas.com.br";

    @Column(name = "reply_to_email", length = 200)
    private String replyToEmail;

    @Column(name = "resend_api_key_encrypted", columnDefinition = "TEXT")
    private String resendApiKeyEncrypted;

    @Enumerated(EnumType.STRING)
    @Column(name = "smtp_preset", nullable = false, length = 30)
    @Builder.Default
    private SmtpPresetType smtpPreset = SmtpPresetType.MICROSOFT_365;

    @Column(name = "smtp_host", length = 200)
    private String smtpHost;

    @Column(name = "smtp_port", nullable = false)
    @Builder.Default
    private Integer smtpPort = 587;

    @Enumerated(EnumType.STRING)
    @Column(name = "smtp_security", nullable = false, length = 20)
    @Builder.Default
    private SmtpSecurityMode smtpSecurity = SmtpSecurityMode.STARTTLS;

    @Column(name = "smtp_username", length = 200)
    private String smtpUsername;

    @Column(name = "smtp_password_encrypted", columnDefinition = "TEXT")
    private String smtpPasswordEncrypted;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
