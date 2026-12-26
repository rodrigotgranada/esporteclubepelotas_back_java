package com.esporteclubepelotas.api.common.email;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailDeliveryStatus;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.model.SmtpSecurityMode;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailDeliveryLogService;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService.ResolvedEmailConfig;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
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
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Primary
@Service
public class ResendEmailService implements EmailService {

    private static final int MAX_CONCURRENT_SMTP_SESSIONS = 2;

    private record CachedSmtpSender(String key, JavaMailSenderImpl sender) {}

    private final EmailSettingService emailSettingService;
    private final EmailDeliveryLogService emailDeliveryLogService;
    private final RestClient restClient;
    private final Semaphore smtpConcurrencyLimiter = new Semaphore(MAX_CONCURRENT_SMTP_SESSIONS, true);
    private final AtomicReference<CachedSmtpSender> cachedSmtpSender = new AtomicReference<>();

    public ResendEmailService(
            EmailSettingService emailSettingService,
            EmailDeliveryLogService emailDeliveryLogService
    ) {
        this.emailSettingService = emailSettingService;
        this.emailDeliveryLogService = emailDeliveryLogService;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(25));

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
        dispatchEmail(inferTemplateType(subject), to, subject, htmlContent, false, null);
    }

    @Override
    public void sendHtmlEmailSync(String to, String subject, String htmlContent) {
        sendHtmlEmailSync(inferTemplateType(subject), to, subject, htmlContent);
    }

    @Override
    public void sendHtmlEmailSync(String templateType, String to, String subject, String htmlContent) {
        String resolvedType = (templateType != null && !templateType.isBlank())
                ? templateType.trim().toUpperCase(Locale.ROOT)
                : inferTemplateType(subject);
        dispatchEmail(resolvedType, to, subject, htmlContent, true, null);
    }

    @Override
    public void sendHtmlEmailWithAttachmentSync(
            String templateType,
            String to,
            String subject,
            String htmlContent,
            EmailAttachment attachment
    ) {
        String resolvedType = (templateType != null && !templateType.isBlank())
                ? templateType.trim().toUpperCase(Locale.ROOT)
                : "DATABASE_BACKUP";
        dispatchEmail(resolvedType, to, subject, htmlContent, true, attachment);
    }

    @Recover
    public void recoverSendHtmlEmail(Exception ex, String to, String subject, String htmlContent) {
        ResolvedEmailConfig config = safeResolveConfig();
        EmailProviderType provider = config != null ? config.provider() : EmailProviderType.MOCK;
        emailDeliveryLogService.record(
                inferTemplateType(subject),
                to,
                subject,
                provider,
                EmailDeliveryStatus.FAILED,
                ex != null ? ex.getMessage() : "Falha após retentativas"
        );
        log.error("❌ [Email] Falha definitiva após retentativas ao enviar e-mail para {} | Assunto: {} | Erro: {}",
                to, subject, ex != null ? ex.getMessage() : "desconhecido", ex);
    }

    private void dispatchEmail(
            String templateType,
            String to,
            String subject,
            String htmlContent,
            boolean throwUserError,
            EmailAttachment attachment
    ) {
        ResolvedEmailConfig config = emailSettingService.getResolvedConfig();
        if (config.provider() == EmailProviderType.MOCK) {
            log.info("📧 [Email Mock - Fallback] Para: {} | Assunto: {}", to, subject);
            emailDeliveryLogService.record(templateType, to, subject, EmailProviderType.MOCK, EmailDeliveryStatus.MOCKED, null);
            return;
        }

        if (config.provider() == EmailProviderType.SMTP) {
            sendViaSmtp(templateType, config, to, subject, htmlContent, throwUserError, attachment);
            return;
        }

        sendViaResend(templateType, config, to, subject, htmlContent, throwUserError, attachment);
    }

    private void sendViaResend(
            String templateType,
            ResolvedEmailConfig config,
            String to,
            String subject,
            String htmlContent,
            boolean throwUserError,
            EmailAttachment attachment
    ) {
        String apiKey = config.resendApiKey();
        if (apiKey == null || apiKey.isBlank() || apiKey.startsWith("mock")) {
            log.info("📧 [Email Mock - Fallback] Para: {} | Assunto: {} (API Key do Resend não configurada)", to, subject);
            emailDeliveryLogService.record(
                    templateType,
                    to,
                    subject,
                    EmailProviderType.MOCK,
                    EmailDeliveryStatus.MOCKED,
                    "API Key do Resend não configurada"
            );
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
            if (attachment != null && attachment.content() != null && attachment.content().length > 0) {
                body.put("attachments", List.of(Map.of(
                        "filename", attachment.filename(),
                        "content", Base64.getEncoder().encodeToString(attachment.content())
                )));
            }

            restClient.post()
                    .uri("/emails")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

            emailDeliveryLogService.record(templateType, to, subject, EmailProviderType.RESEND, EmailDeliveryStatus.SENT, null);
            log.info("✅ [Resend{}] E-mail enviado com sucesso para: {}",
                    config.envFallback() ? " ENV" : "", to);
        } catch (Exception ex) {
            if (throwUserError) {
                String friendlyMessage = formatResendErrorMessage(ex);
                emailDeliveryLogService.record(templateType, to, subject, EmailProviderType.RESEND, EmailDeliveryStatus.FAILED, friendlyMessage);
                throw new BusinessException(friendlyMessage, HttpStatus.BAD_REQUEST);
            }
            throw ex;
        }
    }

    private void sendViaSmtp(
            String templateType,
            ResolvedEmailConfig config,
            String to,
            String subject,
            String htmlContent,
            boolean throwUserError,
            EmailAttachment attachment
    ) {
        boolean acquired = false;
        try {
            acquired = smtpConcurrencyLimiter.tryAcquire(15, TimeUnit.SECONDS);
            if (!acquired) {
                throw new IllegalStateException("Limite de conexões SMTP simultâneas atingido; tente novamente em instantes.");
            }

            JavaMailSenderImpl mailSender = getOrCreateSmtpSender(config);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(config.fromEmail(), config.fromName());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);
            if (config.replyToEmail() != null && !config.replyToEmail().isBlank()) {
                helper.setReplyTo(config.replyToEmail().trim());
            }
            if (attachment != null && attachment.content() != null && attachment.content().length > 0) {
                String contentType = (attachment.contentType() != null && !attachment.contentType().isBlank())
                        ? attachment.contentType()
                        : "application/octet-stream";
                helper.addAttachment(attachment.filename(), new ByteArrayResource(attachment.content()), contentType);
            }

            mailSender.send(message);
            emailDeliveryLogService.record(templateType, to, subject, EmailProviderType.SMTP, EmailDeliveryStatus.SENT, null);
            log.info("✅ [SMTP ({}:{})] E-mail enviado com sucesso para: {}", config.smtpHost(), config.smtpPort(), to);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            if (throwUserError) {
                emailDeliveryLogService.record(templateType, to, subject, EmailProviderType.SMTP, EmailDeliveryStatus.FAILED, ie.getMessage());
                throw new BusinessException("Envio SMTP interrompido.", HttpStatus.INTERNAL_SERVER_ERROR);
            }
            throw new IllegalStateException("Envio SMTP interrompido", ie);
        } catch (Exception ex) {
            if (throwUserError) {
                String friendlyMessage = formatSmtpErrorMessage(config.smtpHost(), ex);
                emailDeliveryLogService.record(templateType, to, subject, EmailProviderType.SMTP, EmailDeliveryStatus.FAILED, friendlyMessage);
                throw new BusinessException(friendlyMessage, HttpStatus.BAD_REQUEST);
            }
            throw new IllegalStateException("Erro ao enviar e-mail via SMTP: " + ex.getMessage(), ex);
        } finally {
            if (acquired) {
                smtpConcurrencyLimiter.release();
            }
        }
    }

    private JavaMailSenderImpl getOrCreateSmtpSender(ResolvedEmailConfig config) {
        String key = buildSmtpCacheKey(config);
        CachedSmtpSender current = cachedSmtpSender.get();
        if (current != null && Objects.equals(current.key(), key)) {
            return current.sender();
        }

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

        cachedSmtpSender.set(new CachedSmtpSender(key, mailSender));
        return mailSender;
    }

    private static String buildSmtpCacheKey(ResolvedEmailConfig config) {
        return String.join("|",
                Objects.toString(config.smtpHost(), ""),
                String.valueOf(config.smtpPort()),
                Objects.toString(config.smtpSecurity(), ""),
                Objects.toString(config.smtpUsername(), ""),
                String.valueOf(Objects.hashCode(config.smtpPassword()))
        );
    }

    private ResolvedEmailConfig safeResolveConfig() {
        try {
            return emailSettingService.getResolvedConfig();
        } catch (Exception ex) {
            return null;
        }
    }

    private static final Pattern RESEND_JSON_MESSAGE_PATTERN =
            Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern RESEND_ALLOWED_EMAIL_PATTERN =
            Pattern.compile("\\(([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})\\)");

    static String formatResendErrorMessage(Exception ex) {
        String raw = ex != null && ex.getMessage() != null ? ex.getMessage() : "";
        String extracted = raw;
        Matcher jsonMatcher = RESEND_JSON_MESSAGE_PATTERN.matcher(raw);
        if (jsonMatcher.find()) {
            extracted = jsonMatcher.group(1);
        }

        String normalized = extracted.toLowerCase(Locale.ROOT);
        if (normalized.contains("only send testing emails to your own email address")
                || normalized.contains("onboarding@resend.dev")) {
            Matcher emailMatcher = RESEND_ALLOWED_EMAIL_PATTERN.matcher(extracted);
            String ownerHint = emailMatcher.find()
                    ? " (" + emailMatcher.group(1) + ")"
                    : "";
            return "O Resend está em modo de testes (remetente onboarding@resend.dev) e só permite envios para o e-mail dono da conta"
                    + ownerHint
                    + ". Utilize esse e-mail como destino ou verifique o domínio oficial no Resend / configure um SMTP na aba 'E-mail & Disparos'.";
        }

        if (normalized.contains("verify a domain") || normalized.contains("domain is not verified")) {
            return "O domínio do remetente ainda não está verificado no Resend. Valide o domínio oficial no painel do Resend ou configure um servidor SMTP na aba 'E-mail & Disparos'.";
        }

        if (normalized.contains("api key is invalid") || raw.contains("401")) {
            return "Chave de API do Resend inválida ou expirada. Revise a credencial na aba 'E-mail & Disparos'.";
        }

        String clean = extracted.replaceAll("\\s+", " ").trim();
        if (clean.isBlank()) {
            return "Não foi possível enviar o e-mail via Resend. Verifique as configurações na aba 'E-mail & Disparos'.";
        }
        return "Falha no disparo via Resend: " + clean;
    }

    static String formatSmtpErrorMessage(String host, Exception ex) {
        String raw = ex != null && ex.getMessage() != null ? ex.getMessage() : "";
        String normalized = raw.toLowerCase(Locale.ROOT);
        String targetHost = host != null && !host.isBlank() ? host : "SMTP";

        if (normalized.contains("authentication failed") || normalized.contains("535")) {
            return "Falha de autenticação no servidor SMTP (" + targetHost + "). Confira usuário e senha de aplicativo na aba 'E-mail & Disparos'.";
        }
        if (normalized.contains("connect timed out") || normalized.contains("could not connect")) {
            return "Não foi possível conectar ao servidor SMTP (" + targetHost + "). Verifique host, porta e modo TLS/SSL na aba 'E-mail & Disparos'.";
        }
        if (raw.isBlank()) {
            return "Falha no disparo via servidor SMTP (" + targetHost + ").";
        }
        return "Falha no disparo via servidor SMTP (" + targetHost + "): " + raw;
    }

    public static String inferTemplateType(String subject) {
        if (subject == null || subject.isBlank()) {
            return "CUSTOM_EMAIL";
        }
        String normalized = subject.toLowerCase(Locale.ROOT);
        if (normalized.contains("teste de configuração") || normalized.contains("[teste]")) {
            return "TEST_EMAIL";
        }
        if (normalized.contains("administrador") && normalized.contains("senha")) {
            return "ADMIN_RESET_PASSWORD";
        }
        if (normalized.contains("redefinição de senha") || normalized.contains("redefinir senha")) {
            return "RESET_PASSWORD";
        }
        if (normalized.contains("novo código")) {
            return "EMAIL_VERIFICATION_RESEND";
        }
        if (normalized.contains("código de verificação")) {
            return "EMAIL_VERIFICATION";
        }
        if (normalized.contains("confirmação de alteração")) {
            return "CHANGE_CONTACT";
        }
        if (normalized.contains("bem-vindo") || normalized.contains("newsletter oficial")) {
            return "NEWSLETTER_WELCOME";
        }
        if (subject.contains("📰") || normalized.contains("matéria")) {
            return "NEWS_NEWSLETTER";
        }
        return "CUSTOM_EMAIL";
    }
}
