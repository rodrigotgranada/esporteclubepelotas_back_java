package com.esporteclubepelotas.api.common.storage;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@ConditionalOnProperty(name = "storage.provider", havingValue = "local")
public class LocalDiskStorageService implements StorageService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp",
            "image/gif",
            "application/pdf",
            "audio/mpeg",
            "audio/wav",
            "audio/ogg",
            "audio/mp4",
            "video/mp4",
            "video/quicktime",
            "video/webm"
    );

    @Value("${app.storage.local.root-dir:/app/uploads}")
    private String rootDirConfig;

    @Value("${app.storage.local.public-base-url:${APP_PUBLIC_URL:http://localhost:7998}}")
    private String publicBaseUrl;

    private Path rootPath;

    @PostConstruct
    public void init() {
        try {
            this.rootPath = Paths.get(rootDirConfig).toAbsolutePath().normalize();
            Files.createDirectories(this.rootPath);
            log.info("💾 LocalDiskStorageService inicializado em: {} (Base URL: {})", this.rootPath, normalizeBaseUrl());
        } catch (IOException ex) {
            throw new IllegalStateException("Não foi possível inicializar o diretório local de uploads: " + rootDirConfig, ex);
        }
    }

    @Override
    public String uploadFile(byte[] bytes, String fileName, String folder, String contentType) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessException("Arquivo vazio não pode ser armazenado.", HttpStatus.BAD_REQUEST);
        }

        String normalizedMime = normalizeMime(contentType);
        if (!ALLOWED_CONTENT_TYPES.contains(normalizedMime)) {
            throw new BusinessException("Tipo de arquivo não permitido para armazenamento: " + normalizedMime, HttpStatus.BAD_REQUEST);
        }

        String safeFileName = (fileName != null ? fileName : "media").replaceAll("[^a-zA-Z0-9._-]", "_");
        String lowerFile = safeFileName.toLowerCase(Locale.ROOT);
        if (lowerFile.endsWith(".svg") || lowerFile.endsWith(".html") || lowerFile.endsWith(".htm")
                || lowerFile.endsWith(".js") || lowerFile.endsWith(".xml")) {
            throw new BusinessException("Extensão de arquivo bloqueada por política de segurança.", HttpStatus.BAD_REQUEST);
        }

        String cleanFolder = sanitizeFolder(folder);
        String uniqueFileName = UUID.randomUUID() + "-" + safeFileName;
        String relativePath = cleanFolder.isEmpty() ? uniqueFileName : cleanFolder + "/" + uniqueFileName;

        try {
            Path targetFile = this.rootPath.resolve(relativePath).normalize();
            if (!targetFile.startsWith(this.rootPath)) {
                throw new BusinessException("Caminho de upload inválido.", HttpStatus.BAD_REQUEST);
            }
            Files.createDirectories(targetFile.getParent());
            Files.write(targetFile, bytes);

            return normalizeBaseUrl() + "/uploads/" + relativePath;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Erro ao gravar arquivo no storage local ({}): {}", relativePath, ex.getMessage(), ex);
            throw new BusinessException("Erro ao salvar arquivo no armazenamento do servidor.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public void deleteFile(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank() || this.rootPath == null) {
            return;
        }

        try {
            String pathPart = fileUrl.trim();
            if (pathPart.startsWith("http://") || pathPart.startsWith("https://")) {
                pathPart = URI.create(pathPart).getPath();
            }
            if (pathPart == null) {
                return;
            }
            int idx = pathPart.indexOf("/uploads/");
            if (idx < 0) {
                return;
            }
            String relative = pathPart.substring(idx + "/uploads/".length()).replaceAll("^/+", "");
            if (relative.isBlank() || relative.contains("..")) {
                return;
            }

            Path targetFile = this.rootPath.resolve(relative).normalize();
            if (targetFile.startsWith(this.rootPath)) {
                Files.deleteIfExists(targetFile);
                log.info("Arquivo removido do storage local: {}", relative);
            }
        } catch (Exception ex) {
            log.warn("Falha ao remover arquivo do storage local ({}): {}", fileUrl, ex.getMessage());
        }
    }

    private String normalizeBaseUrl() {
        String raw = publicBaseUrl != null ? publicBaseUrl.trim() : "";
        return raw.replaceAll("/+$", "");
    }

    private static String sanitizeFolder(String folder) {
        if (folder == null || folder.isBlank()) {
            return "";
        }
        return folder.replace("\\", "/")
                .replace("..", "")
                .replaceAll("[^a-zA-Z0-9/_-]", "")
                .replaceAll("/+", "/")
                .replaceAll("^/|/$", "");
    }

    private static String normalizeMime(String contentType) {
        String normalized = contentType != null ? contentType.trim().toLowerCase(Locale.ROOT) : "";
        if ("image/jpg".equals(normalized)) {
            return "image/jpeg";
        }
        if ("audio/mp3".equals(normalized)) {
            return "audio/mpeg";
        }
        return normalized;
    }
}
