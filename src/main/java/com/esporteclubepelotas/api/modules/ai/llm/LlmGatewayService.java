package com.esporteclubepelotas.api.modules.ai.llm;

import com.esporteclubepelotas.api.modules.ai.config.AiAssistantProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LlmGatewayService {

    private static final BigDecimal INPUT_COST_PER_1K_USD = new BigDecimal("0.000150");
    private static final BigDecimal OUTPUT_COST_PER_1K_USD = new BigDecimal("0.000600");

    private final AiAssistantProperties properties;
    private final AiCircuitBreaker circuitBreaker;
    private final MockStubLlmProviderClient mockClient;
    private final HttpLlmProviderClient httpClient;

    public LlmResponse planAction(LlmRequest request) {
        LlmProviderClient client = resolveClient();
        return circuitBreaker.execute(() -> client.planAction(request));
    }

    public LlmResponse composeGroundedAnswer(LlmRequest request, String toolName, Map<String, Object> toolResult) {
        LlmProviderClient client = resolveClient();
        return circuitBreaker.execute(() -> client.composeGroundedAnswer(request, toolName, toolResult));
    }

    public BigDecimal estimateCostUsd(int inputTokens, int outputTokens, String providerName) {
        if ("mock".equalsIgnoreCase(providerName)) {
            // Custo simulado proporcional para demonstrar auditoria finops localmente
            return computeUsd(inputTokens, outputTokens);
        }
        return computeUsd(inputTokens, outputTokens);
    }

    public AiCircuitBreaker.State getCircuitBreakerState() {
        return circuitBreaker.getState();
    }

    private LlmProviderClient resolveClient() {
        String configured = properties.getProvider() != null ? properties.getProvider().trim() : "mock";
        if ("http".equalsIgnoreCase(configured) || "openai".equalsIgnoreCase(configured)) {
            return httpClient;
        }
        return mockClient;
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
