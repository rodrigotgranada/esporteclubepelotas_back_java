package com.esporteclubepelotas.api.modules.promotion.dto;

import com.esporteclubepelotas.api.modules.promotion.entity.Promotion;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PromotionDto {

    private String id;

    @JsonProperty("_id")
    private String mongoId;

    private String title;
    private String imageUrl;
    private String targetUrl;
    private String buttonLabel;

    @JsonProperty("isActive")
    private boolean isActive;

    private Instant createdAt;
    private Instant updatedAt;

    public static PromotionDto fromEntity(Promotion p) {
        if (p == null) return null;
        String idStr = p.getId() != null ? p.getId().toString() : null;
        return PromotionDto.builder()
                .id(idStr)
                .mongoId(idStr)
                .title(p.getTitle())
                .imageUrl(p.getImageUrl())
                .targetUrl(p.getTargetUrl())
                .buttonLabel(p.getButtonLabel())
                .isActive(p.isActive())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}
