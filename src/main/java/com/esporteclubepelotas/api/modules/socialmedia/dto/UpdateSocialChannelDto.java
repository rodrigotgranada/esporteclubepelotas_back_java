package com.esporteclubepelotas.api.modules.socialmedia.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSocialChannelDto {
    private Boolean enabled;

    @Size(max = 120, message = "O identificador da conta deve ter no máximo 120 caracteres.")
    private String accountHandle;

    @Size(max = 255, message = "O texto de chamada/CTA deve ter no máximo 255 caracteres.")
    private String bioLinkCta;
}
