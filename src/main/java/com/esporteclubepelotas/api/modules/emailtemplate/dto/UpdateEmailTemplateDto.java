package com.esporteclubepelotas.api.modules.emailtemplate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateEmailTemplateDto {

    @NotBlank(message = "O assunto do e-mail é obrigatório")
    @Size(max = 255, message = "O assunto deve ter no máximo 255 caracteres")
    private String subject;

    @Size(max = 255, message = "O pré-cabeçalho deve ter no máximo 255 caracteres")
    private String preheader;

    @NotBlank(message = "A cor do cabeçalho é obrigatória")
    @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Cor de cabeçalho inválida (use #RRGGBB)")
    private String headerBgColor;

    @NotBlank(message = "A cor de destaque é obrigatória")
    @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Cor de destaque inválida (use #RRGGBB)")
    private String accentColor;

    @NotBlank(message = "O título do cabeçalho é obrigatório")
    @Size(max = 160, message = "O título do cabeçalho deve ter no máximo 160 caracteres")
    private String headerTitle;

    @Size(max = 160, message = "O subtítulo do cabeçalho deve ter no máximo 160 caracteres")
    private String headerSubtitle;

    @Size(max = 500, message = "A URL do logo deve ter no máximo 500 caracteres")
    private String logoUrl;

    @Size(max = 500, message = "A URL do banner deve ter no máximo 500 caracteres")
    private String bannerUrl;

    @NotBlank(message = "O título principal do corpo é obrigatório")
    @Size(max = 200, message = "O título principal deve ter no máximo 200 caracteres")
    private String heading;

    @NotBlank(message = "O conteúdo HTML do e-mail é obrigatório")
    private String bodyHtml;

    @Size(max = 80, message = "O texto do botão deve ter no máximo 80 caracteres")
    private String ctaLabel;

    @Size(max = 160, message = "O link do botão deve ter no máximo 160 caracteres")
    private String ctaUrlPlaceholder;

    @Size(max = 500, message = "O texto do rodapé deve ter no máximo 500 caracteres")
    private String footerText;

    private boolean active = true;
}
