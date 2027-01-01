package com.esporteclubepelotas.api.modules.role.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePermissionGroupDto {

    @Size(min = 2, max = 120, message = "O nome deve ter entre 2 e 120 caracteres")
    private String label;

    @Size(max = 255, message = "A descrição deve ter no máximo 255 caracteres")
    private String description;

    private List<String> permissions;

    private Boolean canAccessAdmin;
}
