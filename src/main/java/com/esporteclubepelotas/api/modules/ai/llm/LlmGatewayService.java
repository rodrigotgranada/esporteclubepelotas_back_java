package com.esporteclubepelotas.api.modules.ai.llm;

import com.esporteclubepelotas.api.modules.ai.config.AiAssistantProperties;
import com.esporteclubepelotas.api.modules.setting.service.SettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LlmGatewayService {

    private static final BigDecimal INPUT_COST_PER_1K_USD = new BigDecimal("0.000150");
    private static final BigDecimal OUTPUT_COST_PER_1K_USD = new BigDecimal("0.000600");
    private static final String MOCK_MODEL_NAME = "lobao-mock-stub-1.0";

    private final AiAssistantProperties properties;
    private final AiCircuitBreaker circuitBreaker;
    private final MockStubLlmProviderClient mockClient;
    private final HttpLlmProviderClient httpClient;
    private final SettingService settingService;

    public LlmResponse planAction(LlmRequest request) {
        String active = getActiveProviderKey();
        if ("MOCK".equals(active)) {
            return circuitBreaker.execute(() -> mockClient.planAction(request));
        }
        if ("GEMINI".equals(active)) {
            var cfg = properties.getGemini();
            return circuitBreaker.execute(() -> httpClient.planAction(
                    request, "gemini", cfg.getApiUrl(), resolveKey(cfg.getApiKey()), cfg.getModel()
            ));
        }
        if ("GROQ".equals(active)) {
            var cfg = properties.getGroq();
            return circuitBreaker.execute(() -> httpClient.planAction(
                    request, "groq", cfg.getApiUrl(), resolveKey(cfg.getApiKey()), cfg.getModel()
            ));
        }
        return circuitBreaker.execute(() -> httpClient.planAction(request));
    }

    public LlmResponse composeGroundedAnswer(LlmRequest request, String toolName, Map<String, Object> toolResult) {
        String active = getActiveProviderKey();
        if ("MOCK".equals(active)) {
            return circuitBreaker.execute(() -> mockClient.composeGroundedAnswer(request, toolName, toolResult));
        }
        if ("GEMINI".equals(active)) {
            var cfg = properties.getGemini();
            return circuitBreaker.execute(() -> httpClient.composeGroundedAnswer(
                    request, toolName, toolResult, "gemini", cfg.getApiUrl(), resolveKey(cfg.getApiKey()), cfg.getModel()
            ));
        }
        if ("GROQ".equals(active)) {
            var cfg = properties.getGroq();
            return circuitBreaker.execute(() -> httpClient.composeGroundedAnswer(
                    request, toolName, toolResult, "groq", cfg.getApiUrl(), resolveKey(cfg.getApiKey()), cfg.getModel()
            ));
        }
        return circuitBreaker.execute(() -> httpClient.composeGroundedAnswer(request, toolName, toolResult));
    }

    public String getActiveProviderKey() {
        String configured = settingService.getConfiguredAiProvider()
                .orElse(properties.getProvider() != null ? properties.getProvider() : "mock");
        String norm = configured.trim().toUpperCase(Locale.ROOT);
        if ("GEMINI".equals(norm) || "GROQ".equals(norm) || "MOCK".equals(norm)) {
            return norm;
        }
        if ("HTTP".equals(norm) || "OPENAI".equals(norm)) {
            return "HTTP";
        }
        return "MOCK";
    }

    public String getActiveModelName() {
        return switch (getActiveProviderKey()) {
            case "GEMINI" -> properties.getGemini().getModel();
            case "GROQ" -> properties.getGroq().getModel();
            case "HTTP" -> properties.getModel();
            default -> MOCK_MODEL_NAME;
        };
    }

    public boolean isGeminiConfigured() {
        return !resolveKey(properties.getGemini().getApiKey()).isBlank();
    }

    public boolean isGroqConfigured() {
        return !resolveKey(properties.getGroq().getApiKey()).isBlank();
    }

    public void resetCircuitBreaker() {
        circuitBreaker.reset();
    }

    public BigDecimal estimateCostUsd(int inputTokens, int outputTokens, String providerName) {
        return computeUsd(inputTokens, outputTokens);
    }

    public AiCircuitBreaker.State getCircuitBreakerState() {
        return circuitBreaker.getState();
    }

    private String resolveKey(String specificKey) {
        if (specificKey != null && !specificKey.isBlank()) {
            return specificKey.trim();
        }
        return "";
    }

    private BigDecimal computeUsd(int inputTokens, int outputTokens) {
        BigDecimal inCost = INPUT_COST_PER_1K_USD
                .multiply(BigDecimal.valueOf(Math.max(0, inputTokens)))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        BigDecimal outCost = OUTPUT_COST_PER_1K_USD
                .multiply(BigDecimal.valueOf(Math.max(0, outputTokens)))
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        return inCost.add(outCost);
    }
}
