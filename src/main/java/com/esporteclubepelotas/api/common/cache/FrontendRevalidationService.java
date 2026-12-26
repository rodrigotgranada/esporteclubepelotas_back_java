package com.esporteclubepelotas.api.common.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class FrontendRevalidationService {

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${frontend.url:}")
    private String frontendUrl;

    @Value("${app.frontend.revalidate-url:}")
    private String revalidateFrontendUrl;

    @Value("${app.frontend.revalidate-secret:}")
    private String revalidateSecret;

    public FrontendRevalidationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    public void revalidateAfterCommit(List<String> tags, List<String> paths) {
        String targetBaseUrl = resolveTargetBaseUrl();
        if (targetBaseUrl == null
                || revalidateSecret == null || revalidateSecret.isBlank()) {
            return;
        }

        Runnable task = () -> dispatchAsync(targetBaseUrl, tags, paths);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    String resolveTargetBaseUrl() {
        String candidate = (revalidateFrontendUrl != null && !revalidateFrontendUrl.isBlank())
                ? revalidateFrontendUrl
                : frontendUrl;
        if (candidate == null || candidate.isBlank()) {
            return null;
        }
        return candidate.trim().replaceAll("/+$", "");
    }

    private void dispatchAsync(String baseUrl, List<String> tags, List<String> paths) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "tags", tags != null ? tags : List.of(),
                    "paths", paths != null ? paths : List.of()
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/revalidate"))
                    .timeout(Duration.ofSeconds(3))
                    .header("Content-Type", "application/json")
                    .header("x-revalidate-secret", revalidateSecret)
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            CompletableFuture<HttpResponse<String>> future =
                    httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString());
            future.whenComplete((res, ex) -> {
                if (ex != null) {
                    log.debug("[Revalidate] Falha ao notificar frontend ({}): {}", baseUrl, ex.getMessage());
                } else if (res.statusCode() >= 400) {
                    log.debug("[Revalidate] Frontend retornou HTTP {} para {}", res.statusCode(), baseUrl);
                }
            });
        } catch (Exception ex) {
            log.debug("[Revalidate] Erro ao montar requisição de revalidação: {}", ex.getMessage());
        }
    }
}
