package com.esporteclubepelotas.api.modules.idol.controller;

import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;

import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.idol.dto.CreateAdminIdolDto;
import com.esporteclubepelotas.api.modules.idol.dto.GetIdolsResponseDto;
import com.esporteclubepelotas.api.modules.idol.dto.IdolDto;
import com.esporteclubepelotas.api.modules.idol.dto.UpdateAdminIdolDto;
import com.esporteclubepelotas.api.modules.idol.entity.IdolCategory;
import com.esporteclubepelotas.api.modules.idol.service.IdolAdminService;
import io.swagger.v3.oas.annotations.Operation;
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

@RestController
@RequestMapping("/idols/admin")
@RequiredArgsConstructor
@Tag(name = "Ídolos (Gestão Administrativa)", description = "CRUD de Ídolos, Fotos e Galerias Históricas")

public class IdolAdminController {

    private final IdolAdminService idolAdminService;

    @GetMapping
    @PreAuthorize("@rbac.canRead(authentication, 'idols', 'IDOLS')")
    @Operation(summary = "Listar ídolos para o painel administrativo")
    public ResponseEntity<GetIdolsResponseDto> findAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) IdolCategory category,
            @RequestParam(required = false) Boolean isFeatured) {
        return ResponseEntity.ok(idolAdminService.findAll(page, limit, search, category, isFeatured));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@rbac.canRead(authentication, 'idols', 'IDOLS')")
    @Operation(summary = "Obter detalhes de um ídolo para edição por ID")
    public ResponseEntity<IdolDto> findById(@PathVariable String id) {
        return ResponseEntity.ok(idolAdminService.findById(id));
    }

    @PostMapping
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @AuditLog(module = "IDOLS", action = "CREATE_IDOL", description = "Cadastro de ídolo")
    @Operation(summary = "Cadastrar um novo ídolo no Memorial")
    public ResponseEntity<IdolDto> create(
            @Valid @RequestBody CreateAdminIdolDto dto,
            @CurrentUser UserPrincipal user) {
        String userId = user != null ? user.getId() : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(idolAdminService.create(dto, userId));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @AuditLog(module = "IDOLS", action = "UPDATE_IDOL", description = "Atualização de ídolo")
    @Operation(summary = "Atualizar dados de um ídolo existente")
    public ResponseEntity<IdolDto> update(
            @PathVariable String id,
            @Valid @RequestBody UpdateAdminIdolDto dto,
            @CurrentUser UserPrincipal user) {
        String userId = user != null ? user.getId() : null;
        return ResponseEntity.ok(idolAdminService.update(id, dto, userId));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @AuditLog(module = "IDOLS", action = "DELETE_IDOL", description = "Exclusão de ídolo")
    @Operation(summary = "Exclusão lógica de um ídolo (soft delete)")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String id) {
        return ResponseEntity.ok(idolAdminService.softDelete(id));
    }

    @PostMapping(value = "/upload-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @Operation(summary = "Upload prévio da foto principal do ídolo")
    public ResponseEntity<Map<String, String>> uploadStandalonePhoto(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            @RequestParam(value = "folderId", required = false) String folderId) {
        MultipartFile target = file != null ? file : photo;
        return ResponseEntity.ok(idolAdminService.uploadStandalonePhoto(target, folderId));
    }

    @PostMapping(value = "/upload-gallery", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @Operation(summary = "Upload prévio de fotos para a galeria histórica do ídolo")
    public ResponseEntity<Map<String, Object>> uploadStandaloneGallery(
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "gallery", required = false) List<MultipartFile> gallery,
            @RequestParam(value = "file", required = false) List<MultipartFile> singleFiles,
            @RequestParam(value = "folderId", required = false) String folderId) {
        List<MultipartFile> target = files != null && !files.isEmpty() ? files
                : (gallery != null && !gallery.isEmpty() ? gallery : singleFiles);
        return ResponseEntity.ok(idolAdminService.uploadStandaloneGallery(target, folderId));
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @Operation(summary = "Upload da foto principal do ídolo")
    public ResponseEntity<Map<String, String>> uploadPhoto(
            @PathVariable String id,
            @RequestParam(value = "file", required = false) MultipartFile file, @RequestParam(value = "photo", required = false) MultipartFile photo) {
        MultipartFile target = file != null ? file : photo; return ResponseEntity.ok(idolAdminService.uploadPhoto(id, target));
    }

    @PostMapping(value = "/{id}/gallery", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'idols', 'IDOLS')")
    @Operation(summary = "Upload de fotos para a galeria histórica do ídolo")
    public ResponseEntity<Map<String, Object>> uploadGallery(
            @PathVariable String id,
            @RequestParam(value = "file", required = false) List<MultipartFile> singleFiles,
            @RequestParam(value = "files", required = false) List<MultipartFile> files, @RequestParam(value = "gallery", required = false) List<MultipartFile> gallery) {
        List<MultipartFile> target = files != null && !files.isEmpty() ? files : (gallery != null && !gallery.isEmpty() ? gallery : singleFiles); return ResponseEntity.ok(idolAdminService.uploadGallery(id, target));
    }
}

