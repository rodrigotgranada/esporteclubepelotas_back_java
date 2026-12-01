package com.esporteclubepelotas.api.modules.ai.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiAssistantProperties {

    private String provider = "mock";
    private String apiUrl = "https://api.openai.com/v1";
    private String apiKey = "";
    private String model = "gpt-4o-mini";
    private String promptVersion = "lobao-v1.0";
    private int timeoutMs = 8000;
    private int circuitBreakerFailureThreshold = 3;
    private int circuitBreakerOpenSeconds = 30;

    private ProviderEndpointConfig gemini = new ProviderEndpointConfig(
            "https://generativelanguage.googleapis.com/v1beta/openai",
            "",
            "gemini-2.5-flash-lite"
    );

    private ProviderEndpointConfig groq = new ProviderEndpointConfig(
            "https://api.groq.com/openai/v1",
            "",
            "openai/gpt-oss-120b"
    );

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProviderEndpointConfig {
        private String apiUrl;
        private String apiKey;
        private String model;
    }
}
