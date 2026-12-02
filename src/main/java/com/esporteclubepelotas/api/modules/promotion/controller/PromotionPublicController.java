package com.esporteclubepelotas.api.modules.promotion.controller;

import com.esporteclubepelotas.api.modules.promotion.dto.PromotionDto;
import com.esporteclubepelotas.api.modules.promotion.service.PromotionService;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/promotions/public")
@RequiredArgsConstructor
@Tag(name = "Promoções (Público)", description = "Banner promocional ativo exibido ao abrir o portal")
public class PromotionPublicController {

    private final PromotionService promotionService;
    private final SystemModuleService systemModuleService;

    @GetMapping("/active")
    @Operation(summary = "Obter a promoção ativa atual para exibição modal no portal")
    public ResponseEntity<PromotionDto> getActivePromotion() {
        if (!systemModuleService.isModuleActive("promotions")) {
            return ResponseEntity.noContent().build();
        }
        PromotionDto active = promotionService.getActivePublicPromotion();
        if (active == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(active);
    }
}
