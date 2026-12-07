package com.esporteclubepelotas.api.modules.emailsetting.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TestEmailRequestDto {
    @NotBlank(message = "Informe o e-mail de destino para teste.")
    @Email(message = "Informe um endereço de e-mail válido.")
    private String targetEmail;
}
