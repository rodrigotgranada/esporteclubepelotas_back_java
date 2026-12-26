package com.esporteclubepelotas.api.modules.backup.controller;

import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.backup.dto.DatabaseBackupConfigDto;
import com.esporteclubepelotas.api.modules.backup.dto.DatabaseBackupRequestDto;
import com.esporteclubepelotas.api.modules.backup.dto.DatabaseBackupResponseDto;
import com.esporteclubepelotas.api.modules.backup.service.DatabaseBackupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/database-backup")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("@rbac.hasAnyRole(authentication, 'OWNER')")
@Tag(name = "Database Backup (OWNER)", description = "Backup sob demanda do PostgreSQL com envio por e-mail")
public class DatabaseBackupController {

    private final DatabaseBackupService databaseBackupService;

    @GetMapping("/config")
    @Operation(summary = "Obtém e-mail padrão de destino e modo do provedor para backup manual (OWNER)")
    public ResponseEntity<DatabaseBackupConfigDto> getConfig(@CurrentUser UserPrincipal principal) {
        String fallbackEmail = principal != null ? principal.getEmail() : "";
        return ResponseEntity.ok(databaseBackupService.getBackupConfig(fallbackEmail));
    }

    @PostMapping("/trigger")
    @AuditLog(module = "BACKUP", action = "MANUAL_DATABASE_BACKUP", description = "Backup manual do PostgreSQL enviado por e-mail")
    @Operation(summary = "Gera dump compactado do PostgreSQL e envia por e-mail usando o provedor ativo (OWNER)")
    public ResponseEntity<DatabaseBackupResponseDto> triggerBackup(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody(required = false) DatabaseBackupRequestDto request
    ) {
        String principalEmail = principal != null ? principal.getEmail() : "";
        String targetEmail = (request != null && request.getTargetEmail() != null && !request.getTargetEmail().isBlank())
                ? request.getTargetEmail().trim()
                : databaseBackupService.getBackupConfig(principalEmail).getDefaultTargetEmail();
        return ResponseEntity.ok(databaseBackupService.generateAndSendBackup(targetEmail));
    }
}
