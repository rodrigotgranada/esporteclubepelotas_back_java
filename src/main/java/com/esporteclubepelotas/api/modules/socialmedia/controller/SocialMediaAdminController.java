package com.esporteclubepelotas.api.modules.socialmedia.controller;

import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.socialmedia.dto.CreateSocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialChannelCredentialsDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialChannelDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialCredentialValidationDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.SocialPostDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.UpdateSocialChannelCredentialsDto;
import com.esporteclubepelotas.api.modules.socialmedia.dto.UpdateSocialChannelDto;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import com.esporteclubepelotas.api.modules.socialmedia.service.SocialMediaService;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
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
@RequestMapping("/admin/social-media")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Redes Sociais (Admin)", description = "Submódulos por plataforma, pré-visualização e publicação cruzada")
public class SocialMediaAdminController {

    private final SocialMediaService socialMediaService;
    private final SystemModuleService systemModuleService;

    @GetMapping("/channels")
    @PreAuthorize("@rbac.canRead(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @Operation(summary = "Listar canais (submódulos) de redes sociais configurados")
    public ResponseEntity<List<SocialChannelDto>> listChannels() {
        return ResponseEntity.ok(socialMediaService.listChannels());
    }

    @PatchMapping("/channels/{platform}/toggle")
    @PreAuthorize("@rbac.canWrite(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @AuditLog(module = "SOCIAL_MEDIA", action = "TOGGLE_SOCIAL_CHANNEL", description = "Ativar/desativar submódulo de rede social")
    @Operation(summary = "Ativar ou desativar submódulo de rede social")
    public ResponseEntity<SocialChannelDto> toggleChannel(@PathVariable SocialPlatform platform) {
        systemModuleService.requireModuleActive("social_media", "Redes Sociais");
        return ResponseEntity.ok(socialMediaService.toggleChannel(platform));
    }

    @PutMapping("/channels/{platform}")
    @PreAuthorize("@rbac.canWrite(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @AuditLog(module = "SOCIAL_MEDIA", action = "UPDATE_SOCIAL_CHANNEL", description = "Atualizar dados do canal social")
    @Operation(summary = "Atualizar @handle, CTA e status do canal")
    public ResponseEntity<SocialChannelDto> updateChannel(
            @PathVariable SocialPlatform platform,
            @Valid @RequestBody UpdateSocialChannelDto dto
    ) {
        systemModuleService.requireModuleActive("social_media", "Redes Sociais");
        return ResponseEntity.ok(socialMediaService.updateChannel(platform, dto));
    }

    @GetMapping("/channels/credentials")
    @PreAuthorize("@rbac.hasAnyRole(authentication, 'OWNER')")
    @Operation(summary = "Consultar configurações e credenciais mascaradas dos apps Meta e TikTok (OWNER)")
    public ResponseEntity<List<SocialChannelCredentialsDto>> listChannelCredentials() {
        return ResponseEntity.ok(socialMediaService.listChannelCredentials());
    }

    @PutMapping("/channels/{platform}/credentials")
    @PreAuthorize("@rbac.hasAnyRole(authentication, 'OWNER')")
    @AuditLog(module = "SOCIAL_MEDIA", action = "UPDATE_SOCIAL_CREDENTIALS", description = "Atualizar credenciais criptografadas da rede social")
    @Operation(summary = "Salvar e criptografar credenciais de aplicativo Meta ou TikTok por rede (OWNER)")
    public ResponseEntity<SocialChannelCredentialsDto> updateChannelCredentials(
            @PathVariable SocialPlatform platform,
            @Valid @RequestBody UpdateSocialChannelCredentialsDto dto
    ) {
        return ResponseEntity.ok(socialMediaService.updateChannelCredentials(platform, dto));
    }

    @PostMapping("/channels/{platform}/credentials/validate")
    @PreAuthorize("@rbac.hasAnyRole(authentication, 'OWNER')")
    @AuditLog(module = "SOCIAL_MEDIA", action = "VALIDATE_SOCIAL_CREDENTIALS", description = "Validar conexão das credenciais da rede social")
    @Operation(summary = "Testar e validar credenciais configuradas na API oficial da rede (OWNER)")
    public ResponseEntity<SocialCredentialValidationDto> validateChannelCredentials(
            @PathVariable SocialPlatform platform
    ) {
        return ResponseEntity.ok(socialMediaService.validateChannelCredentials(platform));
    }

    @PostMapping(value = {"/upload-image", "/upload-media"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@rbac.canWrite(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @Operation(summary = "Upload de imagem (PNG/JPG/WEBP) ou vídeo (MP4/MOV/WEBM) para postagem social")
    public ResponseEntity<Map<String, String>> uploadImage(
            @RequestParam(value = "file", required = false) MultipartFile file
    ) {
        systemModuleService.requireModuleActive("social_media", "Redes Sociais");
        return ResponseEntity.ok(socialMediaService.uploadMedia(file));
    }

    @GetMapping("/posts")
    @PreAuthorize("@rbac.canRead(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @Operation(summary = "Listar histórico de postagens e pré-visualizações sociais")
    public ResponseEntity<List<SocialPostDto>> listPosts() {
        return ResponseEntity.ok(socialMediaService.listPosts());
    }

    @PostMapping("/posts")
    @PreAuthorize("@rbac.canWrite(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @AuditLog(module = "SOCIAL_MEDIA", action = "CREATE_SOCIAL_POST", description = "Registrar postagem/prévia em redes sociais")
    @Operation(summary = "Criar postagem cruzada (modo simulação enquanto aguarda APIs oficiais)")
    public ResponseEntity<SocialPostDto> createPost(
            @Valid @RequestBody CreateSocialPostDto dto,
            @CurrentUser UserPrincipal principal
    ) {
        systemModuleService.requireModuleActive("social_media", "Redes Sociais");
        return ResponseEntity.status(HttpStatus.CREATED).body(socialMediaService.createPost(dto, principal));
    }

    @DeleteMapping("/posts/{id}")
    @PreAuthorize("@rbac.canWrite(authentication, 'social_media', 'EDITOR', 'SOCIAL_MEDIA')")
    @AuditLog(module = "SOCIAL_MEDIA", action = "DELETE_SOCIAL_POST", description = "Excluir registro de postagem social")
    @Operation(summary = "Excluir registro do histórico de redes sociais")
    public ResponseEntity<Void> deletePost(@PathVariable UUID id) {
        socialMediaService.deletePost(id);
        return ResponseEntity.noContent().build();
    }
}
