package com.esporteclubepelotas.api.modules.role.controller;

import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.role.dto.CreatePermissionGroupDto;
import com.esporteclubepelotas.api.modules.role.dto.UpdatePermissionGroupDto;
import com.esporteclubepelotas.api.modules.role.entity.PermissionGroup;
import com.esporteclubepelotas.api.modules.role.service.PermissionGroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/admin/permission-groups", "/permission-groups"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Permission Groups", description = "CRUD de grupos/pacotes pré-cadastrados de permissões")
public class PermissionGroupController {

    private final PermissionGroupService permissionGroupService;

    @GetMapping
    @PreAuthorize("@rbac.canRead(authentication, 'users', 'roles.read', 'roles.manage')")
    @Operation(summary = "Listar grupos pré-cadastrados de permissões")
    public ResponseEntity<List<PermissionGroup>> findAll() {
        return ResponseEntity.ok(permissionGroupService.findAll());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@rbac.canRead(authentication, 'users', 'roles.read', 'roles.manage')")
    @Operation(summary = "Obter detalhes de um grupo de permissões")
    public ResponseEntity<PermissionGroup> findById(@PathVariable String id) {
        return ResponseEntity.ok(permissionGroupService.findById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER')")
    @AuditLog(module = "ROLES", action = "CREATE_PERMISSION_GROUP", description = "Criação de grupo de permissões")
    @Operation(summary = "Criar um novo grupo de permissões")
    public ResponseEntity<PermissionGroup> create(@Valid @RequestBody CreatePermissionGroupDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(permissionGroupService.create(dto));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    @AuditLog(module = "ROLES", action = "UPDATE_PERMISSION_GROUP", description = "Atualização de grupo de permissões")
    @Operation(summary = "Atualizar um grupo de permissões")
    public ResponseEntity<PermissionGroup> update(
            @PathVariable String id,
            @Valid @RequestBody UpdatePermissionGroupDto dto
    ) {
        return ResponseEntity.ok(permissionGroupService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    @AuditLog(module = "ROLES", action = "DELETE_PERMISSION_GROUP", description = "Exclusão de grupo de permissões")
    @Operation(summary = "Excluir um grupo de permissões")
    public ResponseEntity<Map<String, Boolean>> delete(@PathVariable String id) {
        permissionGroupService.delete(id);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
