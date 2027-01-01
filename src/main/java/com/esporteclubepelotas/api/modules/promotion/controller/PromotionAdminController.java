package com.esporteclubepelotas.api.modules.promotion.controller;

import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.promotion.dto.CreatePromotionDto;
import com.esporteclubepelotas.api.modules.promotion.dto.PromotionDto;
import com.esporteclubepelotas.api.modules.promotion.dto.UpdatePromotionDto;
import com.esporteclubepelotas.api.modules.promotion.service.PromotionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin/promotions")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Promoções (Administração)", description = "Gestão de banners/popups promocionais exibidos no portal")
public class PromotionAdminController {

    private final PromotionService promotionService;

    @GetMapping
    @PreAuthorize("@rbac.canRead(authentication, 'promotions', 'PROMOTIONS')")
    @Operation(summary = "Listar todas as promoções cadastradas")
    public ResponseEntity<List<PromotionDto>> listAll() {
        return ResponseEntity.ok(promotionService.listAdminPromotions());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@rbac.canRead(authentication, 'promotions', 'PROMOTIONS')")
    @Operation(summary = "Obter detalhes de uma promoção por ID")
    public ResponseEntity<PromotionDto> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(promotionService.getByIdAdmin(id));
    }

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'promotions', 'PROMOTIONS')")
    @Operation(summary = "Upload prévio da arte promocional com contrato canônico ('file')")
    public ResponseEntity<Map<String, String>> uploadImage(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        MultipartFile target = file != null ? file : image;
        return ResponseEntity.ok(promotionService.uploadImage(target));
    }

    @PostMapping
    @PreAuthorize("@rbac.canWrite(authentication, 'promotions', 'PROMOTIONS')")
    @AuditLog(module = "promotions", action = "CREATE_PROMOTION", description = "Cadastro de promoção no portal")
    @Operation(summary = "Cadastrar nova promoção")
    public ResponseEntity<PromotionDto> create(
            @RequestBody @Valid CreatePromotionDto dto,
            @CurrentUser UserPrincipal user
    ) {
        String actorId = user != null ? user.getId() : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(promotionService.create(dto, actorId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@rbac.canWrite(authentication, 'promotions', 'PROMOTIONS')")
    @AuditLog(module = "promotions", action = "UPDATE_PROMOTION", description = "Atualização de promoção")
    @Operation(summary = "Atualizar dados ou arte de uma promoção")
    public ResponseEntity<PromotionDto> update(
            @PathVariable UUID id,
            @RequestBody @Valid UpdatePromotionDto dto,
            @CurrentUser UserPrincipal user
    ) {
        String actorId = user != null ? user.getId() : null;
        return ResponseEntity.ok(promotionService.update(id, dto, actorId));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("@rbac.canWrite(authentication, 'promotions', 'PROMOTIONS')")
    @AuditLog(module = "promotions", action = "TOGGLE_PROMOTION_STATUS", description = "Ativação/desativação de promoção")
    @Operation(summary = "Ativar ou desativar promoção (ativar desativa automaticamente as demais)")
    public ResponseEntity<PromotionDto> toggleStatus(
            @PathVariable UUID id,
            @RequestBody Map<String, Boolean> body,
            @CurrentUser UserPrincipal user
    ) {
        boolean active = body != null && Boolean.TRUE.equals(body.get("isActive"));
        String actorId = user != null ? user.getId() : null;
        return ResponseEntity.ok(promotionService.toggleStatus(id, active, actorId));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@rbac.canWrite(authentication, 'promotions', 'PROMOTIONS')")
    @AuditLog(module = "promotions", action = "DELETE_PROMOTION", description = "Exclusão lógica de promoção")
    @Operation(summary = "Excluir promoção (soft-delete)")
    public ResponseEntity<Map<String, Object>> delete(
            @PathVariable UUID id,
            @CurrentUser UserPrincipal user
    ) {
        String actorId = user != null ? user.getId() : null;
        promotionService.delete(id, actorId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Promoção removida com sucesso."));
    }
}
