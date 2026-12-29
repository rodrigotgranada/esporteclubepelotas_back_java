package com.esporteclubepelotas.api.modules.socialmedia.dto;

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
public class SocialCredentialValidationDto {
    private boolean valid;
    private SocialPlatform platform;
    private SocialPublishMode publishMode;
    private boolean remoteChecked;
    private String accountLabel;
    private String message;
    private Instant validatedAt;
}
