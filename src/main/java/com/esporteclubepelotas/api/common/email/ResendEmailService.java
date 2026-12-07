package com.esporteclubepelotas.api.common.email;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService.ResolvedEmailConfig;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

@Slf4j
@Primary
@Service
public class ResendEmailService implements EmailService {

    private final EmailSettingService emailSettingService;
    private final RestClient restClient;

    public ResendEmailService(EmailSettingService emailSettingService) {
        this.emailSettingService = emailSettingService;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));

        this.restClient = RestClient.builder()
                .baseUrl("https://api.resend.com")
                .requestFactory(requestFactory)
                .build();
    }

    @Async("taskExecutor")
    @Retryable(
            retryFor = { Exception.class },
            maxAttempts = 3,
            backoff = @Backoff(delay = 2000L, multiplier = 2.0)
    )
    @Override
    public void sendHtmlEmail(String to, String subject, String htmlContent) {
        dispatchEmail(to, subject, htmlContent, false);
    }

    @Override
    public void sendHtmlEmailSync(String to, String subject, String htmlContent) {
        dispatchEmail(to, subject, htmlContent, true);
    }

    @Recover
    public void recoverSendHtmlEmail(Exception ex, String to, String subject, String htmlContent) {
        log.error("❌ [Email] Falha definitiva após retentativas ao enviar e-mail para {} | Assunto: {} | Erro: {}",
                to, subject, ex.getMessage(), ex);
    }

    private void dispatchEmail(String to, String subject, String htmlContent, boolean throwUserError) {
        ResolvedEmailConfig config = emailSettingService.getResolvedConfig();
        if (config.provider() == EmailProviderType.MOCK) {
            log.info("📧 [Email Mock - Fallback] Para: {} | Assunto: {}", to, subject);
            return;
        }

        if (config.provider() == EmailProviderType.SMTP) {
            sendViaSmtp(config, to, subject, htmlContent, throwUserError);
            return;
        }

        sendViaResend(config, to, subject, htmlContent, throwUserError);
    }

    private void sendViaResend(
            ResolvedEmailConfig config,
            String to,
            String subject,
            String htmlContent,
            boolean throwUserError
    ) {
        String apiKey = config.resendApiKey();
        if (apiKey == null || apiKey.isBlank() || apiKey.startsWith("mock")) {
            log.info("📧 [Email Mock - Fallback] Para: {} | Assunto: {} (API Key do Resend não configurada)", to, subject);
            return;
        }

        try {
            Map<String, Object> body = new HashMap<>();
            body.put("from", config.formattedFrom());
            body.put("to", List.of(to));
            body.put("subject", subject);
            body.put("html", htmlContent);
            if (config.replyToEmail() != null && !config.replyToEmail().isBlank()) {
                body.put("reply_to", config.replyToEmail().trim());
            }

            restClient.post()
                    .uri("/emails")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            log.info("✅ [Resend{}] E-mail enviado com sucesso para: {}",
                    config.envFallback() ? " ENV" : "", to);
        } catch (Exception ex) {
            if (throwUserError) {
                throw new BusinessException("Falha no disparo via Resend: " + ex.getMessage(), HttpStatus.BAD_REQUEST);
            }
            throw ex;
        }
    }

    private void sendViaSmtp(
            ResolvedEmailConfig config,
            String to,
            String subject,
            String htmlContent,
            boolean throwUserError
    ) {
        try {
            JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
            mailSender.setHost(config.smtpHost());
            mailSender.setPort(config.smtpPort());
            mailSender.setUsername(config.smtpUsername());
            mailSender.setPassword(config.smtpPassword());
            mailSender.setDefaultEncoding(StandardCharsets.UTF_8.name());

            Properties props = mailSender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.connectiontimeout", "5000");
            props.put("mail.smtp.timeout", "10000");
            props.put("mail.smtp.writetimeout", "10000");

            SmtpSecurityMode security = config.smtpSecurity();
            if (security == SmtpSecurityMode.STARTTLS) {
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.starttls.required", "true");
            } else if (security == SmtpSecurityMode.SSL_TLS) {
                props.put("mail.smtp.ssl.enable", "true");
            }

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(config.fromEmail(), config.fromName());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);
            if (config.replyToEmail() != null && !config.replyToEmail().isBlank()) {
                helper.setReplyTo(config.replyToEmail().trim());
            }

            mailSender.send(message);
            log.info("✅ [SMTP ({}:{})] E-mail enviado com sucesso para: {}", config.smtpHost(), config.smtpPort(), to);
        } catch (Exception ex) {
            if (throwUserError) {
                throw new BusinessException("Falha no disparo SMTP (" + config.smtpHost() + "): " + ex.getMessage(), HttpStatus.BAD_REQUEST);
            }
            throw new IllegalStateException("Erro ao enviar e-mail via SMTP: " + ex.getMessage(), ex);
        }
    }
}
