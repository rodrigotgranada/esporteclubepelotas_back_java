package com.esporteclubepelotas.api.modules.systemmodule.service;

import com.esporteclubepelotas.api.common.cache.FrontendRevalidationService;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.role.entity.Role;
import com.esporteclubepelotas.api.modules.role.repository.RoleRepository;
import com.esporteclubepelotas.api.modules.role.service.RoleService;
import com.esporteclubepelotas.api.modules.systemmodule.dto.SystemModuleAccessDto;
import com.esporteclubepelotas.api.modules.systemmodule.dto.UpdateSystemModuleAccessDto;
import com.esporteclubepelotas.api.modules.systemmodule.dto.UpdateSystemModuleStatusDto;
import com.esporteclubepelotas.api.modules.systemmodule.entity.SystemModule;
import com.esporteclubepelotas.api.modules.systemmodule.repository.SystemModuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SystemModuleService {

    private static final List<String> STANDARD_ACTIONS = List.of("read", "create", "update", "delete");

    private final SystemModuleRepository moduleRepository;
    private final RoleRepository roleRepository;
    private final RoleService roleService;
    private final PortalWebSocketHandler webSocketHandler;
    private final FrontendRevalidationService frontendRevalidationService;

    @Cacheable(value = "systemModules", key = "'all'")
    public List<SystemModule> findAll() {
        return moduleRepository.findAllByOrderByCreatedAtAsc();
    }

    @Cacheable(value = "systemModules", key = "'active:' + #slug")
    public boolean isModuleActive(String slug) {
        return moduleRepository.findBySlug(slug)
                .map(SystemModule::isActive)
                .orElse(true);
    }

    public void requireModuleActive(String slug, String resourceName) {
        if (!isModuleActive(slug)) {
            throw new ResourceNotFoundException(resourceName, "módulo", slug);
        }
    }

    public SystemModule findById(String id) {
        return moduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Módulo", "id", id));
    }

    public SystemModuleAccessDto getModuleAccess(String id) {
        SystemModule module = findById(id);
        String slug = module.getSlug().trim().toLowerCase(Locale.ROOT);
        List<Role> roles = roleRepository.findAllWithPermissionsByOrderByNameAsc();

        List<SystemModuleAccessDto.ModuleRoleAccessItemDto> roleItems = roles.stream()
                .map(role -> SystemModuleAccessDto.ModuleRoleAccessItemDto.builder()
                        .roleId(role.getId())
                        .name(role.getName())
                        .label(role.getLabel())
                        .isImmutable(role.isImmutable())
                        .canAccessAdmin(role.isCanAccessAdmin())
                        .actions(extractActionsForModule(role, slug))
                        .build())
                .toList();

        return SystemModuleAccessDto.builder()
                .module(module)
                .roles(roleItems)
                .build();
    }

    @CacheEvict(value = "systemModules", allEntries = true)
    @Transactional
    public SystemModule toggleStatus(String id, UpdateSystemModuleStatusDto dto) {
        SystemModule module = findById(id);

        if (dto != null && dto.getIsActive() != null) {
            module.setActive(dto.getIsActive());
        } else {
            module.setActive(!module.isActive());
        }

        log.info("Status do módulo {} alterado para: {}", module.getName(), module.isActive());
        SystemModule saved = moduleRepository.save(module);
        webSocketHandler.broadcastAfterCommit("system-modules", "UPDATED", saved.getSlug());
        frontendRevalidationService.revalidateAfterCommit(List.of("system-modules"), List.of("/", "/sitemap.xml"));
        return saved;
    }

    @CacheEvict(value = "systemModules", allEntries = true)
    @Transactional
    public SystemModuleAccessDto updateModuleAccess(String id, UpdateSystemModuleAccessDto dto) {
        SystemModule module = findById(id);
        String slug = module.getSlug().trim().toLowerCase(Locale.ROOT);

        if (dto.getIsActive() != null) {
            module.setActive(dto.getIsActive());
            moduleRepository.save(module);
        }

        List<String> modifiedRoleIds = new ArrayList<>();
        if (dto.getRoleGrants() != null) {
            for (UpdateSystemModuleAccessDto.RoleGrantDto grant : dto.getRoleGrants()) {
                if (grant.getRoleId() == null || grant.getRoleId().isBlank()) continue;
                Role role = roleRepository.findWithPermissionsById(grant.getRoleId())
                        .orElseThrow(() -> new ResourceNotFoundException("Cargo", "id", grant.getRoleId()));

                if (role.isImmutable()) {
                    continue;
                }

                if (syncRoleModulePermissions(role, slug, grant.getActions(), grant.getCanAccessAdmin())) {
                    roleRepository.save(role);
                    modifiedRoleIds.add(role.getId());
                }
            }
        }

        if (!modifiedRoleIds.isEmpty()) {
            roleService.revokeSessionsForRoles(modifiedRoleIds);
            webSocketHandler.broadcastAfterCommit("roles", "UPDATED", slug);
        }

        webSocketHandler.broadcastAfterCommit("system-modules", "UPDATED", slug);
        frontendRevalidationService.revalidateAfterCommit(List.of("system-modules"), List.of("/", "/sitemap.xml"));
        return getModuleAccess(id);
    }

    private List<String> extractActionsForModule(Role role, String slug) {
        List<String> perms = role.getPermissions() != null ? role.getPermissions() : List.of();
        if ("OWNER".equalsIgnoreCase(role.getName())
                || "ADMIN".equalsIgnoreCase(role.getName())
                || perms.contains("*")) {
            return STANDARD_ACTIONS;
        }
        if (perms.contains(slug + ".manage") || ("history".equals(slug) && perms.contains("timeline.manage"))) {
            return STANDARD_ACTIONS;
        }
        return STANDARD_ACTIONS.stream()
                .filter(action -> perms.contains(slug + "." + action)
                        || ("read".equals(action) && perms.contains(slug + ".view")))
                .toList();
    }

    private boolean syncRoleModulePermissions(
            Role role,
            String slug,
            List<String> requestedActions,
            Boolean canAccessAdmin
    ) {
        List<String> beforePerms = role.getPermissions() != null
                ? new ArrayList<>(role.getPermissions())
                : new ArrayList<>();

        Set<String> cleanTargetActions = new LinkedHashSet<>();
        if (requestedActions != null) {
            for (String action : requestedActions) {
                if (action != null && STANDARD_ACTIONS.contains(action.trim().toLowerCase(Locale.ROOT))) {
                    cleanTargetActions.add(action.trim().toLowerCase(Locale.ROOT));
                }
            }
        }

        List<String> nextPerms = new ArrayList<>();
        for (String existing : beforePerms) {
            if (existing == null) continue;
            boolean isCurrentModulePerm = existing.startsWith(slug + ".")
                    || ("history".equals(slug) && "timeline.manage".equals(existing));
            if (!isCurrentModulePerm) {
                nextPerms.add(existing);
            }
        }
        for (String action : cleanTargetActions) {
            String permKey = slug + "." + action;
            if (!nextPerms.contains(permKey)) {
                nextPerms.add(permKey);
            }
        }

        boolean permissionsChanged = !new HashSet<>(beforePerms).equals(new HashSet<>(nextPerms))
                || beforePerms.size() != nextPerms.size();
        boolean adminFlagChanged = canAccessAdmin != null && canAccessAdmin != role.isCanAccessAdmin();

        if (permissionsChanged) {
            role.setPermissions(nextPerms);
        }
        if (adminFlagChanged) {
            role.setCanAccessAdmin(canAccessAdmin);
        }
        return permissionsChanged || adminFlagChanged;
    }
}
