package com.esporteclubepelotas.api.modules.user.helper;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ForbiddenException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.modules.role.entity.PermissionGroup;
import com.esporteclubepelotas.api.modules.role.entity.Role;
import com.esporteclubepelotas.api.modules.role.repository.PermissionGroupRepository;
import com.esporteclubepelotas.api.modules.role.repository.RoleRepository;
import com.esporteclubepelotas.api.modules.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Helper centralizado para resolução segura de Cargos e Grupos de Permissões,
 * prevenindo auto-elevação de privilégios e vinculação de pacotes por não-OWNERS.
 */
@Component
@RequiredArgsConstructor
public class UserAccessHelper {

    private final RoleRepository roleRepository;
    private final PermissionGroupRepository permissionGroupRepository;

    public boolean isOwner(Collection<String> actorRoles) {
        if (actorRoles == null || actorRoles.isEmpty()) {
            return false;
        }
        return actorRoles.stream()
                .map(UserHierarchyHelper::normalizeRoleName)
                .anyMatch("OWNER"::equals);
    }

    public boolean isSelf(String actorUserId, User targetUser) {
        return actorUserId != null && !actorUserId.isBlank() && actorUserId.equals(targetUser.getId());
    }

    public void assertNotSelfDestructiveAction(String actorUserId, User targetUser, String actionVerb) {
        if (isSelf(actorUserId, targetUser)) {
            throw new ForbiddenException("Por segurança, você não pode " + actionVerb + " sua própria conta administrativa.");
        }
    }

    public List<Role> resolveRequestedRoles(List<String> roleIds, String singleRole, boolean fallbackToUser) {
        List<String> rawInputs = new ArrayList<>();
        if (roleIds != null && !roleIds.isEmpty()) {
            rawInputs.addAll(roleIds);
        } else if (singleRole != null && !singleRole.isBlank()) {
            rawInputs.add(singleRole);
        } else if (fallbackToUser) {
            rawInputs.add("USER");
        } else {
            throw new BusinessException("Selecione ao menos um cargo (role) para o usuário.");
        }

        Set<Role> resolved = new LinkedHashSet<>();
        for (String raw : rawInputs) {
            if (raw == null || raw.isBlank()) continue;
            String trimmed = raw.trim();
            Role found = roleRepository.findById(trimmed)
                    .or(() -> roleRepository.findByName(UserHierarchyHelper.normalizeRoleName(trimmed)))
                    .orElseThrow(() -> new ResourceNotFoundException("Cargo", "id/name", trimmed));
            resolved.add(found);
        }

        if (resolved.isEmpty()) {
            throw new BusinessException("Selecione ao menos um cargo (role) válido para o usuário.");
        }
        return new ArrayList<>(resolved);
    }

    public List<PermissionGroup> resolveRequestedPermissionGroups(List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return List.of();
        }
        Set<PermissionGroup> resolved = new LinkedHashSet<>();
        for (String raw : groupIds) {
            if (raw == null || raw.isBlank()) continue;
            String trimmed = raw.trim();
            PermissionGroup found = permissionGroupRepository.findById(trimmed)
                    .or(() -> permissionGroupRepository.findByName(trimmed.toUpperCase(Locale.ROOT)))
                    .orElseThrow(() -> new ResourceNotFoundException("Grupo de Permissões", "id/name", trimmed));
            resolved.add(found);
        }
        return new ArrayList<>(resolved);
    }

    public void assertCanAssignPermissionGroupsOnCreate(Collection<String> actorRoles, List<PermissionGroup> groups) {
        if (groups != null && !groups.isEmpty() && !isOwner(actorRoles)) {
            throw new ForbiddenException("Apenas o Proprietário (Owner) pode vincular Grupos de Permissões diretamente a usuários.");
        }
    }

    public void applyRoleUpdateWithHierarchyCheck(
            User targetUser,
            List<Role> nextRoles,
            Collection<String> actorRoles,
            String actorUserId
    ) {
        Set<String> existingSet = targetUser.getEffectiveRoles().stream()
                .map(r -> UserHierarchyHelper.normalizeRoleName(r.getName()))
                .collect(Collectors.toSet());
        Set<String> nextSet = nextRoles.stream()
                .map(r -> UserHierarchyHelper.normalizeRoleName(r.getName()))
                .collect(Collectors.toSet());

        if (!existingSet.equals(nextSet)) {
            if (isSelf(actorUserId, targetUser)) {
                throw new ForbiddenException("Por segurança, você não pode alterar seus próprios cargos (roles).");
            }
            List<String> added = nextSet.stream().filter(n -> !existingSet.contains(n)).toList();
            List<String> removed = existingSet.stream().filter(n -> !nextSet.contains(n)).toList();
            if (!added.isEmpty()) {
                UserHierarchyHelper.checkHierarchyForRoles(actorRoles, added, "promote");
            }
            if (!removed.isEmpty()) {
                UserHierarchyHelper.checkHierarchyForRoles(actorRoles, removed, "edit");
            }
            targetUser.assignRoles(nextRoles);
            targetUser.setTokenVersion(targetUser.getTokenVersion() + 1);
        }
    }

    public void applyPermissionGroupUpdate(
            User targetUser,
            List<PermissionGroup> nextGroups,
            Collection<String> actorRoles,
            String actorUserId
    ) {
        Set<String> existingIds = targetUser.getEffectivePermissionGroups().stream()
                .map(PermissionGroup::getId)
                .collect(Collectors.toSet());
        Set<String> nextIds = nextGroups.stream()
                .map(PermissionGroup::getId)
                .collect(Collectors.toSet());

        if (!existingIds.equals(nextIds)) {
            if (!isOwner(actorRoles)) {
                throw new ForbiddenException("Apenas o Proprietário (Owner) pode alterar Grupos de Permissões vinculados a usuários.");
            }
            if (isSelf(actorUserId, targetUser)) {
                throw new ForbiddenException("Por segurança, você não pode alterar seus próprios Grupos de Permissões.");
            }
            targetUser.assignPermissionGroups(nextGroups);
            targetUser.setTokenVersion(targetUser.getTokenVersion() + 1);
        }
    }
}
