package com.esporteclubepelotas.api.modules.user.service;

import com.esporteclubepelotas.api.common.dto.PageResponseDto;
import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.security.AuthTokenStateService;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.auth.dto.UserSummaryDto;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateDefaults;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateRenderer.RenderedEmail;
import com.esporteclubepelotas.api.modules.emailtemplate.service.EmailTemplateService;
import com.esporteclubepelotas.api.modules.role.entity.PermissionGroup;
import com.esporteclubepelotas.api.modules.role.entity.Role;
import com.esporteclubepelotas.api.modules.role.repository.PermissionGroupRepository;
import com.esporteclubepelotas.api.modules.role.repository.RoleRepository;
import com.esporteclubepelotas.api.modules.user.dto.AdminUpdateUserDto;
import com.esporteclubepelotas.api.modules.user.dto.CheckAvailabilityResponseDto;
import com.esporteclubepelotas.api.modules.user.dto.CreateUserDto;
import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.entity.UserStatus;
import com.esporteclubepelotas.api.modules.user.helper.UserHierarchyHelper;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PermissionGroupRepository permissionGroupRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthTokenStateService authTokenStateService;
    private final StorageService storageService;
    private final EmailService emailService;
    private final EmailTemplateService emailTemplateService;
    private final PortalWebSocketHandler webSocketHandler;
    private final TransactionTemplate transactionTemplate;

    @Value("${frontend.url:https://esporte-clube-pelotas-dev.vercel.app}")
    private String frontendUrl;

    @Transactional(readOnly = true)
    public PageResponseDto<UserSummaryDto> listUsers(int page, int limit, String search, String role, String status) {
        int pageIndex = Math.max(page - 1, 0);
        int pageSize = limit > 0 ? limit : 15;
        Pageable pageable = PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        String searchClean = (search != null && !search.isBlank()) ? search.trim().toLowerCase() : null;
        String roleClean = (role != null && !role.isBlank())
                ? UserHierarchyHelper.normalizeRoleName(role.trim()).toUpperCase()
                : null;

        UserStatus userStatus = null;
        boolean includeInactive = false;

        if (status != null && !status.isBlank()) {
            if ("ALL".equalsIgnoreCase(status.trim())) {
                includeInactive = true;
            } else {
                try {
                    userStatus = UserStatus.valueOf(status.trim().toUpperCase());
                    includeInactive = (userStatus == UserStatus.INACTIVE);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        final boolean targetIncludeInactive = includeInactive;
        final UserStatus targetStatus = userStatus;
        final String targetRole = roleClean;
        final String targetSearch = searchClean;

        Specification<User> spec = (root, q, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (!targetIncludeInactive) {
                predicates.add(cb.isTrue(root.get("isActive")));
            }
            if (targetStatus != null) {
                predicates.add(cb.equal(root.get("status"), targetStatus));
            }
            if (targetRole != null) {
                var rolesJoin = root.join("roles", jakarta.persistence.criteria.JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("role").get("name"), targetRole),
                        cb.equal(rolesJoin.get("name"), targetRole)
                ));
                q.distinct(true);
            }
            if (targetSearch != null) {
                String pattern = "%" + targetSearch + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("firstName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("lastName"), "")), pattern),
                        cb.like(cb.lower(cb.concat(cb.concat(cb.coalesce(root.get("firstName"), ""), " "),
                                cb.coalesce(root.get("lastName"), ""))), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern),
                        cb.like(cb.coalesce(root.get("cpf"), ""), pattern)));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<User> usersPage = userRepository.findAll(spec, pageable);

        List<UserSummaryDto> dtos = usersPage.getContent().stream()
                .map(UserSummaryDto::fromEntity)
                .toList();

        return PageResponseDto.of(dtos, usersPage.getTotalElements(), page, limit);
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getUserById(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));
        return UserSummaryDto.fromEntity(user);
    }

    public Map<String, String> uploadStandaloneAvatar(MultipartFile file, String folderId) {
        String safeFolder = MediaUploadSanitizer.sanitizeFolderId(folderId);
        String ext = MediaUploadSanitizer.extractSafeExtension(file != null ? file.getOriginalFilename() : null, "jpg");
        String fileName = "avatar_" + System.currentTimeMillis() + "." + ext;
        String url = MediaUploadSanitizer.uploadAndVerify(
                file,
                "users/" + safeFolder,
                fileName,
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar foto de perfil para o provedor de mídia.");
        return Map.of("url", url);
    }

    @Transactional
    public UserSummaryDto adminCreate(CreateUserDto dto, MultipartFile avatar, String actorRole) {
        return adminCreate(dto, avatar, actorRole != null ? List.of(actorRole) : List.of());
    }

    @Transactional
    public UserSummaryDto adminCreate(CreateUserDto dto, MultipartFile avatar, Collection<String> actorRoles) {
        String cleanEmail = dto.getEmail().trim().toLowerCase();
        String cleanCpf = dto.getCpf().replaceAll("[^0-9]", "");

        if (userRepository.existsByEmail(cleanEmail)) {
            throw new BusinessException("E-mail já está em uso por outro usuário.");
        }
        if (userRepository.existsByCpf(cleanCpf)) {
            throw new BusinessException("CPF já está em uso por outro usuário.");
        }

        List<Role> targetRoles = resolveRequestedRoles(dto.getRoleIds(), dto.getRole(), true);
        List<String> targetRoleNames = targetRoles.stream().map(Role::getName).toList();

        // Garante que um ADMIN não consiga criar usuários com cargo igual ou superior ao seu (ex: OWNER/ADMIN)
        UserHierarchyHelper.checkHierarchyForRoles(actorRoles, targetRoleNames, "promote");

        // Fase 1: Upload prévio verificado ANTES de inserir o registro no banco
        String resolvedAvatarUrl = MediaUploadSanitizer.sanitizeNullableUrl(dto.getAvatarUrl());
        if (avatar != null && !avatar.isEmpty()) {
            resolvedAvatarUrl = MediaUploadSanitizer.uploadAndVerify(
                    avatar,
                    "users/" + UUID.randomUUID(),
                    "_profile.jpg",
                    MediaUploadSanitizer.MediaKind.IMAGE,
                    storageService,
                    "Falha ao enviar foto de perfil do usuário.");
        }

        User user = User.builder()
                .firstName(dto.getFirstName().trim())
                .lastName(dto.getLastName().trim())
                .email(cleanEmail)
                .cpf(cleanCpf)
                .passwordHash(passwordEncoder.encode(dto.getPassword()))
                .birthDate(dto.getBirthDate())
                .phone(dto.getPhone())
                .avatarUrl(resolvedAvatarUrl)
                .status(UserStatus.ACTIVE)
                .isActive(true)
                .emailVerified(true)
                .mustChangePassword(Boolean.TRUE.equals(dto.getMustChangePassword()))
                .phones(dto.getPhones())
                .addresses(dto.getAddresses())
                .preferences(dto.getPreferences())
                .build();
        user.assignRoles(targetRoles);
        if (dto.getPermissionGroupIds() != null && !dto.getPermissionGroupIds().isEmpty()) {
            user.assignPermissionGroups(resolveRequestedPermissionGroups(dto.getPermissionGroupIds()));
        }

        User savedUser = userRepository.save(user);
        webSocketHandler.broadcastAfterCommit("users", "CREATED", savedUser.getId(), null);
        return UserSummaryDto.fromEntity(savedUser);
    }

    @Transactional
    public UserSummaryDto adminUpdate(String id, AdminUpdateUserDto dto, String actorRole) {
        return adminUpdate(id, dto, actorRole != null ? List.of(actorRole) : List.of());
    }

    @Transactional
    public UserSummaryDto adminUpdate(String id, AdminUpdateUserDto dto, Collection<String> actorRoles) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));

        List<String> existingRoleNames = user.getEffectiveRoleNames();
        boolean isBlocking = (dto.getStatus() == UserStatus.BLOCKED || dto.getStatus() == UserStatus.INACTIVE);
        UserHierarchyHelper.checkHierarchyForRoles(actorRoles, existingRoleNames, isBlocking ? "delete" : "edit");

        if ((dto.getRoleIds() != null && !dto.getRoleIds().isEmpty())
                || (dto.getRole() != null && !dto.getRole().isBlank())) {
            List<Role> requestedRoles = resolveRequestedRoles(dto.getRoleIds(), dto.getRole(), false);
            applyRoleUpdateWithHierarchyCheck(user, requestedRoles, actorRoles);
        }
        if (dto.getPermissionGroupIds() != null) {
            List<PermissionGroup> requestedGroups = resolveRequestedPermissionGroups(dto.getPermissionGroupIds());
            applyPermissionGroupUpdate(user, requestedGroups);
        }

        if (dto.getEmail() != null && !dto.getEmail().isBlank()) {
            String newEmail = dto.getEmail().trim().toLowerCase();
            if (!newEmail.equalsIgnoreCase(user.getEmail())) {
                if (userRepository.existsByEmail(newEmail)) {
                    throw new BusinessException("E-mail já está em uso por outro usuário.");
                }
                user.setEmail(newEmail);
            }
        }

        if (dto.getCpf() != null && !dto.getCpf().isBlank()) {
            String newCpf = dto.getCpf().replaceAll("[^0-9]", "");
            if (!newCpf.equals(user.getCpf())) {
                if (userRepository.existsByCpf(newCpf)) {
                    throw new BusinessException("CPF já está em uso por outro usuário.");
                }
                user.setCpf(newCpf);
            }
        }

        if (dto.getFirstName() != null)
            user.setFirstName(dto.getFirstName().trim());
        if (dto.getLastName() != null)
            user.setLastName(dto.getLastName().trim());
        if (dto.getBirthDate() != null)
            user.setBirthDate(dto.getBirthDate());
        if (dto.getPhone() != null)
            user.setPhone(dto.getPhone().trim());
        if (dto.getStatus() != null) {
            user.setStatus(dto.getStatus());
            if (dto.getStatus() == UserStatus.ACTIVE) {
                user.setFailedLoginAttempts(0);
                user.setLockoutUntil(null);
            }
        }
        if (dto.getAvatarUrl() != null && !MediaUploadSanitizer.isBlobUrl(dto.getAvatarUrl())) {
            user.setAvatarUrl(MediaUploadSanitizer.sanitizeNullableUrl(dto.getAvatarUrl()));
        }
        if (dto.getPhones() != null)
            user.setPhones(dto.getPhones());
        if (dto.getAddresses() != null)
            user.setAddresses(dto.getAddresses());
        if (dto.getPreferences() != null)
            user.setPreferences(dto.getPreferences());

        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
            user.setMustChangePassword(Boolean.TRUE.equals(dto.getMustChangePassword()));
            user.setTokenVersion(user.getTokenVersion() + 1);
        } else if (dto.getMustChangePassword() != null) {
            user.setMustChangePassword(dto.getMustChangePassword());
        }

        User saved = userRepository.save(user);
        authTokenStateService.evictUserTokenState(id);
        webSocketHandler.broadcastAfterCommit("users", "UPDATED", saved.getId(), null);
        return UserSummaryDto.fromEntity(saved);
    }

    public Map<String, String> adminUpdateAvatar(String id, MultipartFile file, String actorRole) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));

        UserHierarchyHelper.checkHierarchyForRoles(
                actorRole != null ? List.of(actorRole) : List.of(),
                user.getEffectiveRoleNames(),
                "edit"
        );

        String avatarUrl = MediaUploadSanitizer.uploadAndVerify(
                file,
                "users/" + id,
                "_profile.jpg",
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar foto de perfil do usuário.");

        transactionTemplate.executeWithoutResult(status -> {
            User target = userRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));
            target.setAvatarUrl(avatarUrl);
            userRepository.save(target);
            webSocketHandler.broadcastAfterCommit("users", "UPDATED", target.getId(), null);
        });

        return Map.of("url", avatarUrl);
    }

    @Transactional
    public UserSummaryDto adminDeleteAvatar(String id, String actorRole) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", id));

        UserHierarchyHelper.checkHierarchyForRoles(
                actorRole != null ? List.of(actorRole) : List.of(),
                user.getEffectiveRoleNames(),
                "edit"
        );

        user.setAvatarUrl(null);
        User saved = userRepository.save(user);
        webSocketHandler.broadcastAfterCommit("users", "UPDATED", saved.getId(), null);
        return UserSummaryDto.fromEntity(saved);
    }

    @Transactional
    public UserSummaryDto updateUserRole(String userId, String roleName, String actorRole) {
        return updateUserRoles(
                userId,
                roleName != null && !roleName.isBlank() ? List.of(roleName) : List.of(),
                actorRole != null ? List.of(actorRole) : List.of()
        );
    }

    @Transactional
    public UserSummaryDto updateUserRoles(String userId, List<String> roleIdentifiers, Collection<String> actorRoles) {
        return updateUserAccess(userId, roleIdentifiers, null, actorRoles);
    }

    @Transactional
    public UserSummaryDto updateUserAccess(
            String userId,
            List<String> roleIdentifiers,
            List<String> permissionGroupIds,
            Collection<String> actorRoles
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        UserHierarchyHelper.checkHierarchyForRoles(actorRoles, user.getEffectiveRoleNames(), "edit");

        if (roleIdentifiers != null && !roleIdentifiers.isEmpty()) {
            List<Role> resolvedRoles = resolveRequestedRoles(roleIdentifiers, null, false);
            applyRoleUpdateWithHierarchyCheck(user, resolvedRoles, actorRoles);
        } else if (permissionGroupIds == null) {
            throw new BusinessException("Selecione ao menos um cargo (role) para o usuário.");
        }

        if (permissionGroupIds != null) {
            List<PermissionGroup> resolvedGroups = resolveRequestedPermissionGroups(permissionGroupIds);
            applyPermissionGroupUpdate(user, resolvedGroups);
        }

        user.setTokenVersion(user.getTokenVersion() + 1);
        User saved = userRepository.save(user);
        authTokenStateService.evictUserTokenState(userId);
        webSocketHandler.broadcastAfterCommit("users", "UPDATED", saved.getId(), null);
        return UserSummaryDto.fromEntity(saved);
    }

    private List<PermissionGroup> resolveRequestedPermissionGroups(List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return List.of();
        }
        Set<PermissionGroup> resolved = new LinkedHashSet<>();
        for (String raw : groupIds) {
            if (raw == null || raw.isBlank()) continue;
            String trimmed = raw.trim();
            PermissionGroup found = permissionGroupRepository.findById(trimmed)
                    .or(() -> permissionGroupRepository.findByName(trimmed.toUpperCase(java.util.Locale.ROOT)))
                    .orElseThrow(() -> new ResourceNotFoundException("Grupo de Permissões", "id/name", trimmed));
            resolved.add(found);
        }
        return new ArrayList<>(resolved);
    }

    private void applyPermissionGroupUpdate(User user, List<PermissionGroup> nextGroups) {
        Set<String> existingIds = user.getEffectivePermissionGroups().stream()
                .map(PermissionGroup::getId)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> nextIds = nextGroups.stream()
                .map(PermissionGroup::getId)
                .collect(java.util.stream.Collectors.toSet());
        if (!existingIds.equals(nextIds)) {
            user.assignPermissionGroups(nextGroups);
            user.setTokenVersion(user.getTokenVersion() + 1);
        }
    }

    private List<Role> resolveRequestedRoles(List<String> roleIds, String singleRole, boolean fallbackToUser) {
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

    private void applyRoleUpdateWithHierarchyCheck(User user, List<Role> nextRoles, Collection<String> actorRoles) {
        Set<String> existingSet = user.getEffectiveRoles().stream()
                .map(r -> UserHierarchyHelper.normalizeRoleName(r.getName()))
                .collect(java.util.stream.Collectors.toSet());
        Set<String> nextSet = nextRoles.stream()
                .map(r -> UserHierarchyHelper.normalizeRoleName(r.getName()))
                .collect(java.util.stream.Collectors.toSet());

        if (!existingSet.equals(nextSet)) {
            List<String> added = nextSet.stream().filter(n -> !existingSet.contains(n)).toList();
            List<String> removed = existingSet.stream().filter(n -> !nextSet.contains(n)).toList();
            if (!added.isEmpty()) {
                UserHierarchyHelper.checkHierarchyForRoles(actorRoles, added, "promote");
            }
            if (!removed.isEmpty()) {
                UserHierarchyHelper.checkHierarchyForRoles(actorRoles, removed, "edit");
            }
            user.assignRoles(nextRoles);
            user.setTokenVersion(user.getTokenVersion() + 1);
        }
    }

    @Transactional
    public UserSummaryDto updateUserStatus(String userId, String statusStr, String actorRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        try {
            UserStatus status = UserStatus.valueOf(statusStr.toUpperCase());
            boolean isBlocking = (status == UserStatus.BLOCKED || status == UserStatus.INACTIVE);
            UserHierarchyHelper.checkHierarchyForRoles(
                    actorRole != null ? List.of(actorRole) : List.of(),
                    user.getEffectiveRoleNames(),
                    isBlocking ? "delete" : "edit"
            );

            user.setStatus(status);
            user.setActive(status != UserStatus.INACTIVE);
            if (status == UserStatus.ACTIVE) {
                user.setFailedLoginAttempts(0);
                user.setLockoutUntil(null);
            } else if (isBlocking) {
                user.setTokenVersion(user.getTokenVersion() + 1);
            }
            User saved = userRepository.save(user);
            authTokenStateService.evictUserTokenState(userId);
            webSocketHandler.broadcastAfterCommit("users", "UPDATED", saved.getId(), null);
            return UserSummaryDto.fromEntity(saved);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Status inválido: " + statusStr);
        }
    }

    @Transactional
    public void adminSoftDelete(String userId, String actorRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        UserHierarchyHelper.checkHierarchyForRoles(
                actorRole != null ? List.of(actorRole) : List.of(),
                user.getEffectiveRoleNames(),
                "delete"
        );

        user.setActive(false);
        user.setStatus(UserStatus.INACTIVE);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        authTokenStateService.evictUserTokenState(userId);
        webSocketHandler.broadcastAfterCommit("users", "DELETED", userId, null);
    }

    @Transactional
    public void adminResendVerification(String userId, String actorRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        UserHierarchyHelper.checkHierarchyForRoles(
                actorRole != null ? List.of(actorRole) : List.of(),
                user.getEffectiveRoleNames(),
                "edit"
        );

        if (user.getStatus() == UserStatus.ACTIVE && user.isEmailVerified()) {
            throw new BusinessException("Usuário já está com e-mail verificado e ativo.");
        }

        String code = String.format("%06d", new SecureRandom().nextInt(1_000_000));
        user.setVerificationCode(code);
        user.setVerificationCodeExpires(Instant.now().plus(60, ChronoUnit.MINUTES));
        userRepository.save(user);

        RenderedEmail rendered = emailTemplateService.renderTemplate(
                EmailTemplateDefaults.KEY_EMAIL_VERIFICATION_RESEND,
                Map.of("codigo", code, "validade_minutos", "60"),
                null
        );
        emailService.sendHtmlEmail(user.getEmail(), rendered.subject(), rendered.html());
    }

    @Transactional
    public void adminForcePasswordReset(String userId, String actorRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário", "id", userId));

        UserHierarchyHelper.checkHierarchyForRoles(
                actorRole != null ? List.of(actorRole) : List.of(),
                user.getEffectiveRoleNames(),
                "edit"
        );

        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        user.setResetPasswordToken(token);
        user.setResetPasswordExpires(Instant.now().plus(60, ChronoUnit.MINUTES));
        userRepository.save(user);

        String baseUrl = (frontendUrl != null && !frontendUrl.isBlank() ? frontendUrl : "http://localhost:7999").replaceAll("/+$", "");
        String resetUrl = baseUrl + "/reset-password?token=" + token;
        RenderedEmail rendered = emailTemplateService.renderTemplate(
                EmailTemplateDefaults.KEY_ADMIN_RESET_PASSWORD,
                Map.of("link_redefinicao", resetUrl, "validade_minutos", "60"),
                null
        );
        emailService.sendHtmlEmail(user.getEmail(), rendered.subject(), rendered.html());
    }

    @Transactional(readOnly = true)
    public CheckAvailabilityResponseDto checkAvailability(String email, String cpf) {
        if (email != null && !email.isBlank()) {
            boolean inUse = userRepository.existsByEmail(email.trim().toLowerCase());
            return CheckAvailabilityResponseDto.builder()
                    .available(!inUse)
                    .message(inUse ? "E-mail já está em uso" : "E-mail disponível")
                    .build();
        }
        if (cpf != null && !cpf.isBlank()) {
            String cleanCpf = cpf.replaceAll("[^0-9]", "");
            boolean inUse = userRepository.existsByCpf(cleanCpf);
            return CheckAvailabilityResponseDto.builder()
                    .available(!inUse)
                    .message(inUse ? "CPF já está em uso" : "CPF disponível")
                    .build();
        }
        return CheckAvailabilityResponseDto.builder().available(true).message("Informe email ou cpf").build();
    }
}
