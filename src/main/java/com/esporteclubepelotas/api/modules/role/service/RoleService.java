package com.esporteclubepelotas.api.modules.role.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.security.AuthTokenStateService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.role.dto.CreateRoleDto;
import com.esporteclubepelotas.api.modules.role.dto.UpdateRoleDto;
import com.esporteclubepelotas.api.modules.role.entity.Role;
import com.esporteclubepelotas.api.modules.role.repository.RoleRepository;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoleService {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final AuthTokenStateService authTokenStateService;
    private final PortalWebSocketHandler webSocketHandler;

    public List<Role> findAll() {
        List<Role> roles = roleRepository.findAll();
        roles.forEach(this::detachPermissions);
        return roles;
    }

    public Role findById(String id) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cargo", "id", id));
        detachPermissions(role);
        return role;
    }

    @Transactional
    public Role createRole(CreateRoleDto dto) {
        String normalizedName = dto.getName().trim().toUpperCase();
        if (roleRepository.findByName(normalizedName).isPresent()) {
            throw new BusinessException("Já existe um cargo com o identificador: " + normalizedName);
        }

        String label = (dto.getLabel() != null && !dto.getLabel().isBlank())
                ? dto.getLabel().trim()
                : normalizedName;

        Role role = Role.builder()
                .name(normalizedName)
                .label(label)
                .description(dto.getDescription() != null ? dto.getDescription().trim() : "")
                .permissions(dto.getPermissions() != null ? new ArrayList<>(dto.getPermissions()) : new ArrayList<>())
                .canAccessAdmin(Boolean.TRUE.equals(dto.getCanAccessAdmin()))
                .build();

        log.info("Criando novo cargo: {}", normalizedName);
        Role saved = roleRepository.save(role);
        detachPermissions(saved);
        webSocketHandler.broadcastAfterCommit("roles", "CREATED", saved.getId());
        return saved;
    }

    @Transactional
    public Role updateRole(String id, UpdateRoleDto dto) {
        Role role = roleRepository.findWithPermissionsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cargo", "id", id));

        if (role.isImmutable()) {
            throw new BusinessException("Cargos nativos e imutáveis não podem ter suas permissões principais alteradas.");
        }

        boolean securityChanged = false;
        if (dto.getLabel() != null) {
            role.setLabel(dto.getLabel().trim());
        }
        if (dto.getDescription() != null) {
            role.setDescription(dto.getDescription().trim());
        }
        if (dto.getPermissions() != null) {
            role.setPermissions(new ArrayList<>(dto.getPermissions()));
            securityChanged = true;
        }
        if (dto.getCanAccessAdmin() != null && dto.getCanAccessAdmin() != role.isCanAccessAdmin()) {
            role.setCanAccessAdmin(dto.getCanAccessAdmin());
            securityChanged = true;
        }

        log.info("Atualizando cargo: {}", role.getName());
        Role saved = roleRepository.save(role);
        if (securityChanged) {
            revokeSessionsForRoles(List.of(saved.getId()));
        }
        detachPermissions(saved);
        webSocketHandler.broadcastAfterCommit("roles", "UPDATED", saved.getId());
        return saved;
    }

    @Transactional
    public void deleteRole(String id) {
        Role role = findById(id);

        if (role.isImmutable()) {
            throw new BusinessException("Cargos do sistema são imutáveis e não podem ser excluídos.");
        }

        revokeSessionsForRoles(List.of(id));
        log.info("Excluindo cargo: {}", role.getName());
        roleRepository.delete(role);
        webSocketHandler.broadcastAfterCommit("roles", "DELETED", id);
    }

    @Transactional
    public void revokeSessionsForRoles(Collection<String> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) return;
        List<String> affectedUserIds = userRepository.findUserIdsByRoleIds(roleIds);
        if (affectedUserIds.isEmpty()) return;

        userRepository.incrementTokenVersionByUserIds(affectedUserIds);
        for (String userId : affectedUserIds) {
            authTokenStateService.evictUserTokenState(userId);
        }
        log.info("🔒 Sessões revalidadas (tokenVersion++) para {} usuário(s) devido à alteração de Role(s).", affectedUserIds.size());
    }

    private void detachPermissions(Role role) {
        if (role != null && role.getPermissions() != null) {
            role.setPermissions(new ArrayList<>(role.getPermissions()));
        }
    }
}
