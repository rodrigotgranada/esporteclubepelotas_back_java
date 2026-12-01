package com.esporteclubepelotas.api.modules.ai.llm;

import lombok.Builder;
import lombok.Value;

import java.util.Map;

@Value
@Builder
public class LlmResponse {
    String answerText;
    String toolCallName;
    Map<String, Object> toolArguments;
    int inputTokens;
    int outputTokens;
    long ttftMs;
    String modelName;
    String providerName;

    public boolean hasToolCall() {
        return toolCallName != null && !toolCallName.isBlank();
    }
}
