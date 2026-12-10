package com.esporteclubepelotas.api.modules.promotion.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.promotion.dto.CreatePromotionDto;
import com.esporteclubepelotas.api.modules.promotion.dto.PromotionDto;
import com.esporteclubepelotas.api.modules.promotion.dto.UpdatePromotionDto;
import com.esporteclubepelotas.api.modules.promotion.entity.Promotion;
import com.esporteclubepelotas.api.modules.promotion.model.PromotionClickMode;
import com.esporteclubepelotas.api.modules.promotion.repository.PromotionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PromotionService {

    private final PromotionRepository promotionRepository;
    private final StorageService storageService;
    private final PortalWebSocketHandler webSocketHandler;

    @Transactional(readOnly = true)
    public PromotionDto getActivePublicPromotion() {
        return promotionRepository.findFirstByIsActiveTrueAndIsDeletedFalseOrderByUpdatedAtDesc()
                .map(PromotionDto::fromEntity)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<PromotionDto> listAdminPromotions() {
        return promotionRepository.findByIsDeletedFalseOrderByIsActiveDescUpdatedAtDesc()
                .stream()
                .map(PromotionDto::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public PromotionDto getByIdAdmin(UUID id) {
        Promotion promo = findActiveRecord(id);
        return PromotionDto.fromEntity(promo);
    }

    public Map<String, String> uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Arquivo da arte da promoção não informado.");
        }
        String ext = MediaUploadSanitizer.extractSafeExtension(file.getOriginalFilename(), "jpg");
        String fileName = "promo-" + UUID.randomUUID() + "." + ext;
        String url = MediaUploadSanitizer.uploadAndVerify(
                file,
                "promotions",
                fileName,
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar a arte da promoção."
        );
        return Map.of("url", url);
    }

    @Transactional
    public PromotionDto create(CreatePromotionDto dto, String actorId) {
        String cleanImage = MediaUploadSanitizer.sanitizeNullableUrl(dto.getImageUrl());
        if (cleanImage == null || cleanImage.isBlank()) {
            throw new BusinessException("A URL da arte da promoção é obrigatória e não pode ser temporária.");
        }

        boolean activate = Boolean.TRUE.equals(dto.getIsActive());
        if (activate) {
            promotionRepository.deactivateOthers(null);
        }

        PromotionClickMode clickMode = dto.getClickMode() != null
                ? dto.getClickMode()
                : PromotionClickMode.BUTTON_ONLY;
        boolean showButton = resolveShowButton(clickMode, dto.getShowButton());

        Promotion promo = Promotion.builder()
                .title(dto.getTitle().trim())
                .imageUrl(cleanImage)
                .targetUrl(sanitizeTargetUrl(dto.getTargetUrl()))
                .buttonLabel(trimOrNull(dto.getButtonLabel()))
                .clickMode(clickMode)
                .showButton(showButton)
                .isActive(activate)
                .isDeleted(false)
                .createdById(actorId)
                .updatedById(actorId)
                .build();

        Promotion saved = promotionRepository.save(promo);
        log.info("Promoção criada: id={}, title={}, isActive={}, por usuário={}", saved.getId(), saved.getTitle(), saved.isActive(), actorId);
        webSocketHandler.broadcastAfterCommit("promotions", "CREATED", saved.getId().toString());
        return PromotionDto.fromEntity(saved);
    }

    @Transactional
    public PromotionDto update(UUID id, UpdatePromotionDto dto, String actorId) {
        Promotion promo = findActiveRecord(id);

        if (dto.getTitle() != null && !dto.getTitle().isBlank()) {
            promo.setTitle(dto.getTitle().trim());
        }
        if (dto.getImageUrl() != null) {
            if (MediaUploadSanitizer.isBlobUrl(dto.getImageUrl())) {
                throw new BusinessException("Não é permitido salvar URL temporária (blob:) para a arte.");
            }
            String cleanImage = MediaUploadSanitizer.sanitizeNullableUrl(dto.getImageUrl());
            if (cleanImage != null) {
                promo.setImageUrl(cleanImage);
            }
        }
        if (dto.getTargetUrl() != null) {
            promo.setTargetUrl(sanitizeTargetUrl(dto.getTargetUrl()));
        }
        if (dto.getButtonLabel() != null) {
            promo.setButtonLabel(trimOrNull(dto.getButtonLabel()));
        }
        if (dto.getClickMode() != null) {
            promo.setClickMode(dto.getClickMode());
        }
        PromotionClickMode effectiveMode = promo.getClickMode() != null
                ? promo.getClickMode()
                : PromotionClickMode.BUTTON_ONLY;
        if (effectiveMode == PromotionClickMode.BUTTON_ONLY) {
            promo.setShowButton(true);
        } else if (dto.getShowButton() != null) {
            promo.setShowButton(dto.getShowButton());
        }
        if (dto.getIsActive() != null) {
            if (dto.getIsActive()) {
                promotionRepository.deactivateOthers(id);
            }
            promo.setActive(dto.getIsActive());
        }
        promo.setUpdatedById(actorId);

        Promotion saved = promotionRepository.save(promo);
        log.info("Promoção atualizada: id={}, isActive={}, por usuário={}", saved.getId(), saved.isActive(), actorId);
        webSocketHandler.broadcastAfterCommit("promotions", "UPDATED", saved.getId().toString());
        return PromotionDto.fromEntity(saved);
    }

    @Transactional
    public PromotionDto toggleStatus(UUID id, boolean active, String actorId) {
        Promotion promo = findActiveRecord(id);
        if (active) {
            promotionRepository.deactivateOthers(id);
        }
        promo.setActive(active);
        promo.setUpdatedById(actorId);

        Promotion saved = promotionRepository.save(promo);
        log.info("Status da promoção alterado: id={}, isActive={}, por usuário={}", saved.getId(), saved.isActive(), actorId);
        webSocketHandler.broadcastAfterCommit("promotions", active ? "ACTIVATED" : "DEACTIVATED", saved.getId().toString());
        return PromotionDto.fromEntity(saved);
    }

    @Transactional
    public void delete(UUID id, String actorId) {
        Promotion promo = findActiveRecord(id);
        promo.setActive(false);
        promo.setDeleted(true);
        promo.setUpdatedById(actorId);
        promotionRepository.save(promo);
        log.info("Promoção excluída (soft-delete): id={}, por usuário={}", id, actorId);
        webSocketHandler.broadcastAfterCommit("promotions", "DELETED", id.toString());
    }

    private static boolean resolveShowButton(PromotionClickMode mode, Boolean requestedShowButton) {
        if (mode == PromotionClickMode.BUTTON_ONLY) {
            return true;
        }
        return requestedShowButton == null || requestedShowButton;
    }

    private Promotion findActiveRecord(UUID id) {
        return promotionRepository.findById(id)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Promoção", "id", id.toString()));
    }

    private String trimOrNull(String val) {
        if (val == null || val.isBlank()) return null;
        return val.trim();
    }

    private String sanitizeTargetUrl(String url) {
        if (url == null || url.isBlank()) return null;
        String trimmed = url.trim();
        if (trimmed.startsWith("/") || trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            return trimmed;
        }
        throw new BusinessException("O link de destino deve iniciar com https://, http:// ou /.");
    }
}
