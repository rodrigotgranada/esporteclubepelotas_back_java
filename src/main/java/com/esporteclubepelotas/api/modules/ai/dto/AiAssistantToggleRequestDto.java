package com.esporteclubepelotas.api.modules.ai.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiAssistantToggleRequestDto {

    @NotNull(message = "Informe o campo enabled (true ou false).")
    private Boolean enabled;
}
