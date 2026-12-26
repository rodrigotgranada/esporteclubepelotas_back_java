package com.esporteclubepelotas.api.modules.poll.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VotePollDto {

    @NotNull(message = "A opção escolhida é obrigatória.")
    private UUID optionId;

    @Size(max = 120, message = "O nome completo deve ter no máximo 120 caracteres.")
    private String voterName;

    @Size(max = 128, message = "Identificador de navegador inválido.")
    private String deviceToken;
}

