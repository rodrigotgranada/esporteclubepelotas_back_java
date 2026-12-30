package com.esporteclubepelotas.api.modules.socialmedia.dto;

import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialMediaType;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlacement;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SocialPostDto {
    private UUID id;
    private String newsArticleId;
    private String newsTitle;
    private String articleUrl;
    private String imageUrl;
    private SocialMediaType mediaType;
    private SocialPlacement placement;
    private String caption;
    private String createdByName;
    private List<SocialPostTargetDto> targets;
    private Instant createdAt;

    public static SocialPostDto fromEntity(SocialPost post) {
        List<SocialPostTargetDto> targetDtos = post.getTargets() != null
                ? post.getTargets().stream().map(SocialPostTargetDto::fromEntity).toList()
                : Collections.emptyList();

        return SocialPostDto.builder()
                .id(post.getId())
                .newsArticleId(post.getNewsArticleId())
                .newsTitle(post.getNewsTitle())
                .articleUrl(post.getArticleUrl())
                .imageUrl(post.getImageUrl())
                .mediaType(post.getMediaType() != null ? post.getMediaType() : SocialMediaType.IMAGE)
                .placement(post.getPlacement() != null ? post.getPlacement() : SocialPlacement.FEED)
                .caption(post.getCaption() != null ? post.getCaption() : "")
                .createdByName(post.getCreatedByName())
                .targets(targetDtos)
                .createdAt(post.getCreatedAt())
                .build();
    }
}
