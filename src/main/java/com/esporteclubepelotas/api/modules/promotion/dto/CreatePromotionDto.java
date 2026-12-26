package com.esporteclubepelotas.api.modules.promotion.dto;

import com.esporteclubepelotas.api.modules.promotion.model.PromotionClickMode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class CreatePromotionDto {

    @NotBlank(message = "O título da promoção é obrigatório.")
    @Size(max = 160, message = "O título deve ter no máximo 160 caracteres.")
    private String title;

    @NotBlank(message = "A imagem da promoção é obrigatória.")
    private String imageUrl;

    @Size(max = 500, message = "O link de destino deve ter no máximo 500 caracteres.")
    private String targetUrl;

    @Size(max = 80, message = "O texto do botão deve ter no máximo 80 caracteres.")
    private String buttonLabel;

    private PromotionClickMode clickMode;

    private Boolean showButton;

    private Boolean isActive;
}
