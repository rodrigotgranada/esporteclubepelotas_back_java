package com.esporteclubepelotas.api.modules.promotion.dto;

import com.esporteclubepelotas.api.modules.promotion.entity.Promotion;
import com.esporteclubepelotas.api.modules.promotion.model.PromotionClickMode;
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
    private PromotionClickMode clickMode;

    @JsonProperty("showButton")
    private boolean showButton;

    @JsonProperty("isActive")
    private boolean isActive;

    private Instant createdAt;
    private Instant updatedAt;

    public static PromotionDto fromEntity(Promotion p) {
        if (p == null) return null;
        String idStr = p.getId() != null ? p.getId().toString() : null;
        PromotionClickMode mode = p.getClickMode() != null ? p.getClickMode() : PromotionClickMode.BUTTON_ONLY;
        return PromotionDto.builder()
                .id(idStr)
                .mongoId(idStr)
                .title(p.getTitle())
                .imageUrl(p.getImageUrl())
                .targetUrl(p.getTargetUrl())
                .buttonLabel(p.getButtonLabel())
                .clickMode(mode)
                .showButton(mode == PromotionClickMode.BUTTON_ONLY || p.isShowButton())
                .isActive(p.isActive())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}
