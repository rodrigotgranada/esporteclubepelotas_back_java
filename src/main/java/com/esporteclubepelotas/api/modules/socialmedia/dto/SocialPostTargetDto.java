package com.esporteclubepelotas.api.modules.socialmedia.dto;

import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPostTarget;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialTargetStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SocialPostTargetDto {
    private UUID id;
    private SocialPlatform platform;
    private boolean channelEnabledSnapshot;
    private String customCaption;
    private SocialTargetStatus targetStatus;
    private String externalPostId;
    private String externalPostUrl;
    private String errorMessage;
    private Instant publishedAt;

    public static SocialPostTargetDto fromEntity(SocialPostTarget target) {
        return SocialPostTargetDto.builder()
                .id(target.getId())
                .platform(target.getPlatform())
                .channelEnabledSnapshot(target.isChannelEnabledSnapshot())
                .customCaption(target.getCustomCaption())
                .targetStatus(target.getTargetStatus())
                .externalPostId(target.getExternalPostId())
                .externalPostUrl(target.getExternalPostUrl())
                .errorMessage(target.getErrorMessage())
                .publishedAt(target.getPublishedAt())
                .build();
    }
}
