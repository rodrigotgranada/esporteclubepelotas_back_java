package com.esporteclubepelotas.api.modules.ai.llm;

import lombok.Builder;
import lombok.Value;

import java.util.List;
import java.util.Map;

@Value
@Builder
public class LlmRequest {
    String userPrompt;
    String systemInstructions;
    String promptVersion;
    String mode; // FAN_CHAT ou ADMIN_COPILOT
    List<String> availableTools;
    List<String> availableToolDescriptions;
    Map<String, Object> metadata;
}
