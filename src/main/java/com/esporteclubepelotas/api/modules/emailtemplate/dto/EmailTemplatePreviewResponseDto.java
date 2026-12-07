package com.esporteclubepelotas.api.modules.emailtemplate.dto;

import lombok.Builder;

@Builder
public record EmailTemplatePreviewResponseDto(
        String templateKey,
        String subject,
        String html
) {}
