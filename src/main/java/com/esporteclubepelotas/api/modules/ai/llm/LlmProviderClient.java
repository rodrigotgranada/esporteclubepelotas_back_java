package com.esporteclubepelotas.api.modules.ai.llm;

import java.util.Map;

public interface LlmProviderClient {

    String providerKey();

    LlmResponse planAction(LlmRequest request);

    LlmResponse composeGroundedAnswer(LlmRequest request, String toolName, Map<String, Object> toolResult);
}
