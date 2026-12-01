package com.esporteclubepelotas.api.modules.ai.llm;

import com.esporteclubepelotas.api.modules.ai.config.AiAssistantProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class HttpLlmProviderClient implements LlmProviderClient {

    private final AiAssistantProperties properties;
    private final ObjectMapper objectMapper;

    public HttpLlmProviderClient(AiAssistantProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public String providerKey() {
        return "http";
    }

    @Override
    public LlmResponse planAction(LlmRequest request) {
        return planAction(
                request,
                providerKey(),
                properties.getApiUrl(),
                properties.getApiKey(),
                properties.getModel()
        );
    }

    public LlmResponse planAction(
            LlmRequest request,
            String resolvedProviderKey,
            String apiUrl,
            String apiKey,
            String modelName
    ) {
        List<String> tools = request.getAvailableToolDescriptions() != null && !request.getAvailableToolDescriptions().isEmpty()
                ? request.getAvailableToolDescriptions()
                : (request.getAvailableTools() != null ? request.getAvailableTools() : List.of());

        String systemPrompt = request.getSystemInstructions() + "\n"
                + "Você deve responder ESTRITAMENTE um único objeto JSON válido (sem markdown), neste formato:\n"
                + "{\"action\":\"TOOL\"|\"ANSWER\",\"toolName\":string|null,\"toolArguments\":object,\"answer\":string|null}\n"
                + "Regras:\n"
                + "- Use action=\"TOOL\" para TODA pergunta factual sobre o clube: próximo jogo, lances, elenco, Estádio Boca do Lobo, planos de sócio, notícias, cores, símbolos, mascote, escudo, bandeira, hino, história, fundação, títulos ou rascunho.\n"
                + "- Para cores, mascote, escudo, bandeira, hino, fundação, história ou títulos, chame buscarIdentidadeClube.\n"
                + "- Use action=\"ANSWER\" EXCLUSIVAMENTE para saudações simples (ex.: oi, olá, bom dia, obrigado).\n"
                + "- Nunca invente campos extras em toolArguments.\n"
                + "Tools disponíveis:\n- " + String.join("\n- ", tools);
        return invokeChatCompletions(systemPrompt, request.getUserPrompt(), true, resolvedProviderKey, apiUrl, apiKey, modelName);
    }

    @Override
    public LlmResponse composeGroundedAnswer(LlmRequest request, String toolName, Map<String, Object> toolResult) {
        return composeGroundedAnswer(
                request,
                toolName,
                toolResult,
                providerKey(),
                properties.getApiUrl(),
                properties.getApiKey(),
                properties.getModel()
        );
    }

    public LlmResponse composeGroundedAnswer(
            LlmRequest request,
            String toolName,
            Map<String, Object> toolResult,
            String resolvedProviderKey,
            String apiUrl,
            String apiKey,
            String modelName
    ) {
        try {
            String contextJson = objectMapper.writeValueAsString(toolResult);
            String systemPrompt = "Você é o Assistente do Lobão (E.C. Pelotas, Áureo-Cerúleo — cores oficiais Azul Cerúleo e Amarelo Ouro). "
                    + "Responda em português exclusivamente com base nos dados JSON fornecidos pela tool '"
                    + toolName + "'. Nunca invente cores, placares, datas ou nomes. "
                    + "Escreva em formato limpo para chat (evite tabelas Markdown largas; use listas curtas com '•' e seja objetivo, até ~900 caracteres).";
            String userMessage = "Pergunta: " + request.getUserPrompt() + "\nDados oficiais JSON: " + contextJson;
            return invokeChatCompletions(systemPrompt, userMessage, false, resolvedProviderKey, apiUrl, apiKey, modelName);
        } catch (AiProviderUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiProviderUnavailableException("Falha ao serializar contexto grounded para LLM HTTP.", ex);
        }
    }

    private LlmResponse invokeChatCompletions(
            String systemPrompt,
            String userMessage,
            boolean expectStructuredJson,
            String resolvedProviderKey,
            String configuredApiUrl,
            String configuredApiKey,
            String configuredModel
    ) {
        String baseUrl = (configuredApiUrl != null ? configuredApiUrl : properties.getApiUrl()).replaceAll("/+$", "");
        String apiKey = configuredApiKey != null ? configuredApiKey.trim() : "";
        String modelName = configuredModel != null && !configuredModel.isBlank()
                ? configuredModel.trim()
                : properties.getModel();

        boolean isLocalEndpoint = baseUrl.contains("localhost")
                || baseUrl.contains("127.0.0.1")
                || baseUrl.contains("host.docker.internal");

        if (apiKey.isBlank() && !isLocalEndpoint) {
            throw new AiProviderUnavailableException(
                    "Chave de API não configurada para o provedor '" + resolvedProviderKey + "'."
            );
        }

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeout = Math.max(500, properties.getTimeoutMs());
        factory.setConnectTimeout(Duration.ofMillis(timeout));
        factory.setReadTimeout(Duration.ofMillis(timeout));

        RestClient client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();

        Map<String, Object> payload = Map.of(
                "model", modelName,
                "temperature", 0.1,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userMessage)
                )
        );

        long startNs = System.nanoTime();
        try {
            RestClient.RequestBodySpec req = client.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON);
            if (!apiKey.isBlank()) {
                req = req.header("Authorization", "Bearer " + apiKey);
            }
            String rawBody = req.body(payload).retrieve().body(String.class);

            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            return parseCompletionResponse(rawBody, elapsedMs, expectStructuredJson, resolvedProviderKey, modelName);
        } catch (HttpStatusCodeException | ResourceAccessException ex) {
            throw new AiProviderUnavailableException("Falha/Timeout na API do provedor LLM: " + ex.getMessage(), ex);
        } catch (Exception ex) {
            throw new AiProviderUnavailableException("Erro inesperado ao consultar API LLM: " + ex.getMessage(), ex);
        }
    }

    private LlmResponse parseCompletionResponse(
            String rawBody,
            long elapsedMs,
            boolean expectStructuredJson,
            String resolvedProviderKey,
            String modelName
    ) throws Exception {
        JsonNode root = objectMapper.readTree(rawBody);
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        int inputTokens = root.path("usage").path("prompt_tokens").asInt(0);
        int outputTokens = root.path("usage").path("completion_tokens").asInt(0);

        if (!expectStructuredJson) {
            return LlmResponse.builder()
                    .answerText(content)
                    .inputTokens(inputTokens)
                    .outputTokens(outputTokens)
                    .ttftMs(elapsedMs)
                    .modelName(modelName)
                    .providerName(resolvedProviderKey)
                    .build();
        }

        JsonNode parsed = objectMapper.readTree(stripCodeFences(content));
        String action = parsed.path("action").asText("ANSWER");
        String toolName = "TOOL".equalsIgnoreCase(action) ? parsed.path("toolName").asText(null) : null;
        Map<String, Object> toolArgs = parsed.has("toolArguments") && parsed.get("toolArguments").isObject()
                ? objectMapper.convertValue(parsed.get("toolArguments"), new TypeReference<>() {})
                : Map.of();

        return LlmResponse.builder()
                .answerText(parsed.path("answer").isNull() ? null : parsed.path("answer").asText(null))
                .toolCallName(toolName)
                .toolArguments(toolArgs)
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .ttftMs(elapsedMs)
                .modelName(modelName)
                .providerName(resolvedProviderKey)
                .build();
    }

    private String stripCodeFences(String content) {
        String trimmed = content != null ? content.trim() : "";
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        return trimmed;
    }
}
