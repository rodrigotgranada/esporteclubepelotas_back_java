package com.esporteclubepelotas.api.modules.ai.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiPostMatchDraftRequestDto {

    @NotNull(message = "matchId é obrigatório.")
    private UUID matchId;

    private String categoryId;

    @Pattern(regexp = "INSTITUCIONAL|VIBRANTE|TECNICO", message = "tone inválido.")
    @Builder.Default
    private String tone = "INSTITUCIONAL";
}
