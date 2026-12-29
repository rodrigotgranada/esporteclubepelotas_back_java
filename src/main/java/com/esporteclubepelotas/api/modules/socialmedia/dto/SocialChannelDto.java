package com.esporteclubepelotas.api.modules.socialmedia.dto;

import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPublishMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SocialChannelDto {
    private String id;
    private SocialPlatform platform;
    private String displayName;
    private boolean enabled;
    private SocialPublishMode publishMode;
    private String accountHandle;
    private String bioLinkCta;
    private boolean connected;
    private Instant updatedAt;

    public static SocialChannelDto fromEntity(SocialChannel entity) {
        boolean hasToken = entity.getEncryptedAccessToken() != null && !entity.getEncryptedAccessToken().isBlank();
        return SocialChannelDto.builder()
                .id(entity.getId())
                .platform(entity.getPlatform())
                .displayName(entity.getDisplayName())
                .enabled(entity.isEnabled())
                .publishMode(entity.getPublishMode())
                .accountHandle(entity.getAccountHandle())
                .bioLinkCta(entity.getBioLinkCta())
                .connected(hasToken)
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
