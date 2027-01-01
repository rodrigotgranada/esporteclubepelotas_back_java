package com.esporteclubepelotas.api.modules.timeline.controller;

import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;

import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.timeline.dto.*;
import com.esporteclubepelotas.api.modules.timeline.service.TimelineAdminService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/timeline/admin")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Linha do Tempo (Gestão Administrativa)", description = "CRUD de marcos históricos do Pelotas com upload de imagens")

public class TimelineAdminController {

    private final TimelineAdminService timelineAdminService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @GetMapping
    @PreAuthorize("@rbac.canRead(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @Operation(summary = "Listar marcos históricos para o painel de administração com filtros")
    public ResponseEntity<GetTimelineResponseDto> findAll(@ModelAttribute QueryTimelineDto query) {
        return ResponseEntity.ok(timelineAdminService.findAll(query));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@rbac.canRead(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @Operation(summary = "Obter detalhes de um marco histórico por ID")
    public ResponseEntity<TimelineEventDto> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(timelineAdminService.findById(id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @AuditLog(module = "HISTORY", action = "CREATE_TIMELINE_EVENT", description = "Criação de marco histórico (multipart)")
    @Operation(summary = "Criar novo marco histórico com foto opcional (Multipart)")
    public ResponseEntity<TimelineEventDto> createMultipart(
            @RequestParam("data") String dataJson,
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestPart(value = "photo", required = false) MultipartFile photoFile,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        try {
            CreateTimelineEventDto dto = objectMapper.readValue(dataJson, CreateTimelineEventDto.class);
            var violations = validator.validate(dto);
            if (!violations.isEmpty()) {
                throw new IllegalArgumentException(violations.iterator().next().getMessage());
            }
            String userId = principal != null ? principal.getId() : null;
            return ResponseEntity.status(HttpStatus.CREATED).body(timelineAdminService.create(dto, file != null ? file : photoFile, userId));
        } catch (Exception e) {
            log.error("Erro ao processar JSON de criação do marco histórico: {}", e.getMessage(), e);
            throw new IllegalArgumentException("Payload 'data' inválido: " + e.getMessage());
        }
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @AuditLog(module = "HISTORY", action = "CREATE_TIMELINE_EVENT", description = "Criação de marco histórico (json)")
    @Operation(summary = "Criar novo marco histórico sem upload direto de arquivo (JSON puro)")
    public ResponseEntity<TimelineEventDto> createJson(
            @RequestBody @Valid CreateTimelineEventDto dto,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String userId = principal != null ? principal.getId() : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(timelineAdminService.create(dto, null, userId));
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @AuditLog(module = "HISTORY", action = "UPDATE_TIMELINE_EVENT", description = "Atualização de marco histórico (multipart)")
    @Operation(summary = "Atualizar marco histórico existente com foto opcional (Multipart)")
    public ResponseEntity<TimelineEventDto> updateMultipart(
            @PathVariable UUID id,
            @RequestParam(value = "data", required = false) String dataJson,
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestPart(value = "photo", required = false) MultipartFile photoFile
    ) {
        UpdateTimelineEventDto dto = null;
        if (dataJson != null && !dataJson.isBlank()) {
            try {
                dto = objectMapper.readValue(dataJson, UpdateTimelineEventDto.class);
                var violations = validator.validate(dto);
                if (!violations.isEmpty()) {
                    throw new IllegalArgumentException(violations.iterator().next().getMessage());
                }
            } catch (Exception e) {
                log.error("Erro ao converter payload JSON de atualização do marco: {}", e.getMessage(), e);
                throw new IllegalArgumentException("Payload 'data' inválido: " + e.getMessage());
            }
        }
        return ResponseEntity.ok(timelineAdminService.update(id, dto, file != null ? file : photoFile));
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @AuditLog(module = "HISTORY", action = "UPDATE_TIMELINE_EVENT", description = "Atualização de marco histórico (json)")
    @Operation(summary = "Atualizar marco histórico existente diretamente via JSON")
    public ResponseEntity<TimelineEventDto> updateJson(
            @PathVariable UUID id,
            @RequestBody @Valid UpdateTimelineEventDto dto
    ) {
        return ResponseEntity.ok(timelineAdminService.update(id, dto, null));
    }

    @PostMapping(value = "/upload-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @Operation(summary = "Upload prévio de imagem para marco histórico ou mini-galeria")
    public ResponseEntity<Map<String, String>> uploadStandalonePhoto(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            @RequestParam(value = "folderId", required = false) String folderId
    ) {
        MultipartFile target = file != null ? file : photo;
        return ResponseEntity.ok(timelineAdminService.uploadStandalonePhoto(target, folderId));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@rbac.canWrite(authentication, 'history', 'timeline.manage', 'HISTORY')")
    @AuditLog(module = "HISTORY", action = "DELETE_TIMELINE_EVENT", description = "Exclusão de marco histórico")
    @Operation(summary = "Inativar marco histórico (Soft delete)")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        timelineAdminService.delete(id);
        return ResponseEntity.noContent().build();
    }
}

