package com.esporteclubepelotas.api.modules.backup.service;

import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.email.EmailService.EmailAttachment;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.modules.backup.dto.DatabaseBackupConfigDto;
import com.esporteclubepelotas.api.modules.backup.dto.DatabaseBackupResponseDto;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class DatabaseBackupService {

    static final long MAX_ATTACHMENT_BYTES = 24L * 1024L * 1024L;
    private static final DateTimeFormatter FILE_TIMESTAMP_FMT =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC);

    public record PostgresTarget(String host, int port, String database, String sslMode) {}

    private final EmailService emailService;
    private final EmailSettingService emailSettingService;
    private final AtomicBoolean inFlight = new AtomicBoolean(false);

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${spring.datasource.username:}")
    private String datasourceUsername;

    @Value("${spring.datasource.password:}")
    private String datasourcePassword;

    @Value("${app.backup.pg-dump-bin:pg_dump}")
    private String pgDumpBin;

    @Value("${app.backup.email-to:}")
    private String configuredBackupEmailTo;

    public DatabaseBackupConfigDto getBackupConfig(String authenticatedEmail) {
        var resolvedConfig = emailSettingService.getResolvedConfig();
        String provider = resolvedConfig != null && resolvedConfig.provider() != null
                ? resolvedConfig.provider().name()
                : EmailProviderType.MOCK.name();
        String fromEmail = resolvedConfig != null && resolvedConfig.fromEmail() != null
                ? resolvedConfig.fromEmail().trim()
                : "";
        boolean onboardingMode = EmailProviderType.RESEND.name().equals(provider)
                && fromEmail.toLowerCase(Locale.ROOT).endsWith("@resend.dev");

        String defaultTarget = resolveDefaultTargetEmail(configuredBackupEmailTo, authenticatedEmail);
        return DatabaseBackupConfigDto.builder()
                .defaultTargetEmail(defaultTarget)
                .provider(provider)
                .onboardingMode(onboardingMode)
                .build();
    }

    static String resolveDefaultTargetEmail(
            String configuredEmailTo,
            String authenticatedEmail
    ) {
        if (configuredEmailTo != null && !configuredEmailTo.isBlank()) {
            return configuredEmailTo.trim().toLowerCase(Locale.ROOT);
        }
        return authenticatedEmail != null ? authenticatedEmail.trim().toLowerCase(Locale.ROOT) : "";
    }

    public DatabaseBackupResponseDto generateAndSendBackup(String targetEmail) {
        String recipient = targetEmail != null ? targetEmail.trim().toLowerCase(Locale.ROOT) : "";
        if (recipient.isBlank()) {
            throw new BusinessException("Informe o e-mail de destino para receber o backup.", HttpStatus.BAD_REQUEST);
        }

        if (!inFlight.compareAndSet(false, true)) {
            throw new BusinessException("Já existe um backup em andamento. Aguarde a conclusão.", HttpStatus.CONFLICT);
        }

        Path tempDump = null;
        try {
            PostgresTarget target = parsePostgresJdbcUrl(datasourceUrl);
            var resolvedConfig = emailSettingService.getResolvedConfig();
            EmailProviderType activeProvider = resolvedConfig != null ? resolvedConfig.provider() : EmailProviderType.MOCK;
            if (activeProvider == EmailProviderType.MOCK) {
                throw new BusinessException(
                        "Configure um provedor de e-mail real (Resend ou SMTP) na aba 'E-mail & Disparos' antes de enviar backups.",
                        HttpStatus.BAD_REQUEST
                );
            }

            Instant now = Instant.now();
            String timestamp = FILE_TIMESTAMP_FMT.format(now);
            String dumpName = "ecpelotas_db_" + timestamp + ".dump";
            String zipName = "ecpelotas_db_" + timestamp + ".zip";

            tempDump = Files.createTempFile("ecp-pgdump-", ".dump");
            runPgDump(target, tempDump);

            byte[] rawDump = Files.readAllBytes(tempDump);
            if (rawDump.length == 0) {
                throw new BusinessException("O arquivo de dump gerado está vazio.", HttpStatus.INTERNAL_SERVER_ERROR);
            }

            byte[] zipBytes = packageAsZip(dumpName, rawDump);
            validateAttachmentSize(zipBytes.length);

            String subject = "[Backup Manual DB] Portal E.C. Pelotas - " + timestamp;
            String html = buildBackupEmailHtml(target.database(), zipName, zipBytes.length, timestamp);

            emailService.sendHtmlEmailWithAttachmentSync(
                    "DATABASE_BACKUP",
                    recipient,
                    subject,
                    html,
                    new EmailAttachment(zipName, zipBytes, "application/zip")
            );

            log.info("✅ [Backup Manual] Dump '{}' ({} bytes) enviado para {} via {}",
                    zipName, zipBytes.length, recipient, activeProvider.name());

            return DatabaseBackupResponseDto.builder()
                    .recipientEmail(recipient)
                    .filename(zipName)
                    .sizeBytes(zipBytes.length)
                    .provider(activeProvider.name())
                    .executedAt(now)
                    .message("Backup do banco gerado e enviado com sucesso para " + recipient + ".")
                    .build();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("❌ [Backup Manual] Erro inesperado ao gerar backup: {}", ex.getMessage(), ex);
            throw new BusinessException("Falha ao gerar backup do banco: " + ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        } finally {
            if (tempDump != null) {
                try {
                    Files.deleteIfExists(tempDump);
                } catch (IOException ignored) {
                    log.warn("Não foi possível remover arquivo temporário de dump: {}", tempDump);
                }
            }
            inFlight.set(false);
        }
    }

    static PostgresTarget parsePostgresJdbcUrl(String rawUrl) {
        if (rawUrl == null || !rawUrl.trim().toLowerCase(Locale.ROOT).startsWith("jdbc:postgresql://")) {
            throw new BusinessException(
                    "O backup direto pelo painel é suportado apenas quando o banco ativo é PostgreSQL.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String stripped = rawUrl.trim().substring("jdbc:".length());
        URI uri = URI.create(stripped);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BusinessException("Host PostgreSQL inválido na URL de conexão.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        int port = uri.getPort() > 0 ? uri.getPort() : 5432;
        String path = uri.getPath() != null ? uri.getPath().replaceAll("^/+", "") : "";
        if (path.isBlank()) {
            throw new BusinessException("Nome do banco PostgreSQL ausente na URL de conexão.", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        String sslMode = extractQueryParam(uri.getRawQuery(), "sslmode");
        return new PostgresTarget(host, port, path, sslMode);
    }

    private static String extractQueryParam(String rawQuery, String key) {
        if (rawQuery == null || rawQuery.isBlank()) return null;
        for (String pair : rawQuery.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2 && key.equalsIgnoreCase(kv[0])) {
                return kv[1];
            }
        }
        return null;
    }

    static byte[] packageAsZip(String entryName, byte[] payload) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(payload);
            zos.closeEntry();
            zos.finish();
            return baos.toByteArray();
        }
    }

    static void validateAttachmentSize(long sizeBytes) {
        if (sizeBytes > MAX_ATTACHMENT_BYTES) {
            throw new BusinessException(
                    "O dump excedeu o limite de 24 MB para envio por e-mail. Utilize o script backup-vps.sh no servidor.",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private void runPgDump(PostgresTarget target, Path outputFile) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(
                pgDumpBin,
                "-h", target.host(),
                "-p", String.valueOf(target.port()),
                "-U", datasourceUsername != null ? datasourceUsername : "",
                "-d", target.database(),
                "-Fc",
                "--no-owner",
                "--no-privileges",
                "-f", outputFile.toAbsolutePath().toString()
        );
        pb.redirectErrorStream(true);
        if (datasourcePassword != null) {
            pb.environment().put("PGPASSWORD", datasourcePassword);
        }
        if (target.sslMode() != null && !target.sslMode().isBlank()) {
            pb.environment().put("PGSSLMODE", target.sslMode());
        }

        Process process;
        try {
            process = pb.start();
        } catch (IOException ex) {
            throw new BusinessException(
                    "Utilitário 'pg_dump' não encontrado no servidor da API. Rode em container Linux com postgresql-client instalado.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String processOutput = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        boolean finished = process.waitFor(90, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new BusinessException("Tempo limite excedido ao executar pg_dump.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        if (process.exitValue() != 0) {
            log.error("❌ [Backup Manual] pg_dump retornou código {}: {}", process.exitValue(), processOutput);
            throw new BusinessException("Erro ao executar pg_dump no banco de dados.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static String buildBackupEmailHtml(String dbName, String zipName, long sizeBytes, String timestampUtc) {
        String sizeKb = String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0);
        return "<div style=\"font-family:Arial,sans-serif;max-width:600px;margin:0 auto;padding:24px;background:#0a1224;color:#f8fafc;border-radius:12px;\">"
                + "<h2 style=\"color:#fbbf24;margin-top:0;\">Backup Manual do Banco de Dados</h2>"
                + "<p>Um backup completo do PostgreSQL foi gerado sob demanda pelo Painel Administrativo (OWNER).</p>"
                + "<ul style=\"line-height:1.8;color:#cbd5e1;\">"
                + "<li><strong>Banco:</strong> " + dbName + "</li>"
                + "<li><strong>Arquivo anexo:</strong> " + zipName + " (" + sizeKb + ")</li>"
                + "<li><strong>Data/Hora (UTC):</strong> " + timestampUtc + "</li>"
                + "</ul>"
                + "<p style=\"font-size:12px;color:#94a3b8;\">Para restaurar o arquivo .dump interno, utilize <code>pg_restore</code> em uma instância PostgreSQL 17. As mídias de /app/uploads continuam protegidas pelo backup diário local da VPS.</p>"
                + "</div>";
    }
}
