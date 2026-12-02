package com.esporteclubepelotas.api.modules.role.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.role.dto.CreatePermissionGroupDto;
import com.esporteclubepelotas.api.modules.role.dto.UpdatePermissionGroupDto;
import com.esporteclubepelotas.api.modules.role.entity.PermissionGroup;
import com.esporteclubepelotas.api.modules.role.repository.PermissionGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PermissionGroupService {

    private final PermissionGroupRepository permissionGroupRepository;
    private final PortalWebSocketHandler webSocketHandler;

    public List<PermissionGroup> findAll() {
        List<PermissionGroup> groups = permissionGroupRepository.findAllByOrderByLabelAsc();
        groups.forEach(this::detachPermissions);
        return groups;
    }

    public PermissionGroup findById(String id) {
        PermissionGroup group = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo de Permissões", "id", id));
        detachPermissions(group);
        return group;
    }

    @Transactional
    public PermissionGroup create(CreatePermissionGroupDto dto) {
        String normalizedName = dto.getName().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "_");
        if (permissionGroupRepository.findByName(normalizedName).isPresent()) {
            throw new BusinessException("Já existe um grupo com o identificador: " + normalizedName);
        }

        PermissionGroup group = PermissionGroup.builder()
                .name(normalizedName)
                .label(dto.getLabel().trim())
                .description(dto.getDescription() != null ? dto.getDescription().trim() : "")
                .permissions(sanitizePermissions(dto.getPermissions()))
                .build();

        PermissionGroup saved = permissionGroupRepository.save(group);
        detachPermissions(saved);
        webSocketHandler.broadcastAfterCommit("permission-groups", "CREATED", saved.getId());
        return saved;
    }

    @Transactional
    public PermissionGroup update(String id, UpdatePermissionGroupDto dto) {
        PermissionGroup group = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo de Permissões", "id", id));

        if (dto.getLabel() != null && !dto.getLabel().isBlank()) {
            group.setLabel(dto.getLabel().trim());
        }
        if (dto.getDescription() != null) {
            group.setDescription(dto.getDescription().trim());
        }
        if (dto.getPermissions() != null) {
            group.setPermissions(sanitizePermissions(dto.getPermissions()));
        }

        PermissionGroup saved = permissionGroupRepository.save(group);
        detachPermissions(saved);
        webSocketHandler.broadcastAfterCommit("permission-groups", "UPDATED", saved.getId());
        return saved;
    }

    @Transactional
    public void delete(String id) {
        PermissionGroup group = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo de Permissões", "id", id));
        permissionGroupRepository.delete(group);
        webSocketHandler.broadcastAfterCommit("permission-groups", "DELETED", id);
    }

    private List<String> sanitizePermissions(List<String> permissions) {
        if (permissions == null) return new ArrayList<>();
        return permissions.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .distinct()
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    private void detachPermissions(PermissionGroup group) {
        if (group != null && group.getPermissions() != null) {
            group.setPermissions(new ArrayList<>(group.getPermissions()));
        }
    }
}
