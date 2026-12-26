package com.esporteclubepelotas.api.modules.emailtemplate.dto;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record EmailTemplateDto(
        String id,
        String templateKey,
        String name,
        String description,
        String subject,
        String preheader,
        String headerBgColor,
        String accentColor,
        String headerTitle,
        String headerSubtitle,
        String logoUrl,
        String bannerUrl,
        String heading,
        String bodyHtml,
        String ctaLabel,
        String ctaUrlPlaceholder,
        String footerText,
        List<String> availableVariables,
        boolean active,
        Instant updatedAt
) {}
