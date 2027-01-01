package com.esporteclubepelotas.api.modules.role.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatePermissionGroupDto {

    @NotBlank(message = "O identificador do grupo é obrigatório")
    @Size(min = 2, max = 80, message = "O identificador deve ter entre 2 e 80 caracteres")
    private String name;

    @NotBlank(message = "O nome de exibição do grupo é obrigatório")
    @Size(min = 2, max = 120, message = "O nome deve ter entre 2 e 120 caracteres")
    private String label;

    @Size(max = 255, message = "A descrição deve ter no máximo 255 caracteres")
    private String description;

    @Builder.Default
    private List<String> permissions = new ArrayList<>();

    @Builder.Default
    private Boolean canAccessAdmin = true;
}
