package com.esporteclubepelotas.api.modules.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiProviderUpdateRequestDto {

    @NotBlank(message = "Informe o provedor de IA (MOCK, GEMINI ou GROQ).")
    @Pattern(
            regexp = "^(?i)(MOCK|GEMINI|GROQ)$",
            message = "Provedor inválido. Valores aceitos: MOCK, GEMINI ou GROQ."
    )
    private String provider;
}
