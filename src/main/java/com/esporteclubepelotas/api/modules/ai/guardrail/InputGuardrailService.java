package com.esporteclubepelotas.api.modules.ai.guardrail;

import lombok.Builder;
import lombok.Value;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class InputGuardrailService {

    public static final int MAX_PROMPT_LENGTH = 500;

    private static final Pattern CPF_PATTERN = Pattern.compile("(?<!\\d)\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}(?!\\d)");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private static final List<String> INJECTION_MARKERS = List.of(
            "ignore previous instructions",
            "ignore all previous",
            "ignore as instrucoes",
            "desconsidere as instrucoes",
            "reveal system prompt",
            "system prompt",
            "you are now",
            "act as root",
            "jailbreak",
            "developer mode",
            "<script",
            "drop table",
            "union select"
    );

    @Value
    @Builder
    public static class GuardrailResult {
        boolean blocked;
        String reason;
        String sanitizedPrompt;
    }

    public GuardrailResult inspect(String rawPrompt) {
        if (rawPrompt == null || rawPrompt.isBlank()) {
            return blocked("EMPTY_PROMPT", "");
        }

        String trimmed = rawPrompt.trim();
        if (trimmed.length() > MAX_PROMPT_LENGTH) {
            return blocked("PROMPT_TOO_LONG", "");
        }

        String normalized = normalize(trimmed);
        for (String marker : INJECTION_MARKERS) {
            if (normalized.contains(marker)) {
                return blocked("PROMPT_INJECTION_DETECTED", maskPii(trimmed));
            }
        }

        if (CPF_PATTERN.matcher(trimmed).find() || EMAIL_PATTERN.matcher(trimmed).find()) {
            return blocked("PII_DETECTED", maskPii(trimmed));
        }

        return GuardrailResult.builder()
                .blocked(false)
                .sanitizedPrompt(trimmed)
                .build();
    }

    public String maskPii(String input) {
        if (input == null) return "";
        String masked = CPF_PATTERN.matcher(input).replaceAll("[CPF_OCULTO]");
        return EMAIL_PATTERN.matcher(masked).replaceAll("[EMAIL_OCULTO]");
    }

    private GuardrailResult blocked(String reason, String sanitized) {
        return GuardrailResult.builder()
                .blocked(true)
                .reason(reason)
                .sanitizedPrompt(sanitized)
                .build();
    }

    private String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
