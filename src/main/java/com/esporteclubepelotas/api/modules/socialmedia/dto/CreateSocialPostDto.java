package com.esporteclubepelotas.api.modules.socialmedia.dto;

import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateSocialPostDto {

    private String newsArticleId;

    @Size(max = 255, message = "O título da matéria vinculada deve ter no máximo 255 caracteres.")
    private String newsTitle;

    @NotBlank(message = "Informe o link da matéria para direcionar o torcedor.")
    @Size(max = 1000, message = "O link da matéria deve ter no máximo 1000 caracteres.")
    private String articleUrl;

    @NotBlank(message = "Informe ou envie a imagem ou vídeo da postagem.")
    @Size(max = 1000, message = "A URL da mídia deve ter no máximo 1000 caracteres.")
    private String imageUrl;

    private SocialMediaType mediaType;

    @NotBlank(message = "Escreva a descrição da postagem.")
    @Size(max = 4000, message = "A descrição deve ter no máximo 4000 caracteres.")
    private String caption;

    @NotEmpty(message = "Selecione pelo menos uma rede social ativa.")
    private List<SocialPlatform> platforms;

    private Map<SocialPlatform, String> customCaptions;
}
