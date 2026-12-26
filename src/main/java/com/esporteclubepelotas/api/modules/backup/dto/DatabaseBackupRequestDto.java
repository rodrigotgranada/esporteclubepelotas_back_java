package com.esporteclubepelotas.api.modules.backup.dto;

import jakarta.validation.constraints.Email;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DatabaseBackupRequestDto {

    @Email(message = "Informe um e-mail de destino válido.")
    private String targetEmail;
}
