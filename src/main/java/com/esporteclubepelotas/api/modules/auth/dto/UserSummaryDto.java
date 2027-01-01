package com.esporteclubepelotas.api.modules.auth.dto;

import com.esporteclubepelotas.api.modules.user.entity.AddressItem;
import com.esporteclubepelotas.api.modules.user.entity.PendingChangeItem;
import com.esporteclubepelotas.api.modules.user.entity.PhoneItem;
import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.entity.UserPreferences;
import com.esporteclubepelotas.api.modules.user.entity.UserStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserSummaryDto {
    private String id;

    @JsonProperty("_id")
    public String getMongoId() {
        return id;
    }

    private String firstName;
    private String lastName;
    private String email;
    private boolean emailVerified;
    private String cpf;
    private LocalDate birthDate;
    private String phone;
    private String avatarUrl;
    private RoleSummaryDto role;
    private List<RoleSummaryDto> roles;
    private List<PermissionGroupSummaryDto> permissionGroups;
    private List<String> permissions;
    @JsonProperty("canAccessAdmin")
    private boolean canAccessAdmin;
    private UserStatus status;
    private boolean mustChangePassword;
    private boolean isActive;

    // Quadro Social / ElevenTickets
    private boolean isSocio;
    private String eleventicketsId;
    private String socioPlanName;
    private String socioStatus;
    private String socioSyncMode;
    private LocalDate socioSince;
    private Instant socioLastSyncedAt;

    private List<PhoneItem> phones;
    private List<AddressItem> addresses;
    private UserPreferences preferences;
    private List<PendingChangeItem> pendingChanges;

    private Instant createdAt;
    private Instant updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoleSummaryDto {
        private String id;
        @JsonProperty("_id")
        public String getMongoId() {
            return id;
        }
        private String name;
        private String label;
        @JsonProperty("canAccessAdmin")
        private boolean canAccessAdmin;
        private List<String> permissions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionGroupSummaryDto {
        private String id;
        private String name;
        private String label;
        @JsonProperty("canAccessAdmin")
        private boolean canAccessAdmin;
        private List<String> permissions;
    }

    public static UserSummaryDto fromEntity(User user) {
        if (user == null) return null;

        java.util.List<com.esporteclubepelotas.api.modules.role.entity.Role> effectiveRoles = user.getEffectiveRoles();
        java.util.List<RoleSummaryDto> roleDtos = effectiveRoles.stream()
                .map(r -> RoleSummaryDto.builder()
                        .id(r.getId())
                        .name(r.getName())
                        .label(r.getLabel())
                        .canAccessAdmin(r.isCanAccessAdmin())
                        .permissions(r.getPermissions() != null
                                ? new java.util.ArrayList<>(r.getPermissions())
                                : java.util.List.of())
                        .build())
                .toList();

        java.util.List<com.esporteclubepelotas.api.modules.role.entity.PermissionGroup> effectiveGroups =
                user.getEffectivePermissionGroups();
        java.util.List<PermissionGroupSummaryDto> permissionGroupDtos = effectiveGroups.stream()
                .map(g -> PermissionGroupSummaryDto.builder()
                        .id(g.getId())
                        .name(g.getName())
                        .label(g.getLabel())
                        .canAccessAdmin(g.isCanAccessAdmin())
                        .permissions(g.getPermissions() != null
                                ? new java.util.ArrayList<>(g.getPermissions())
                                : java.util.List.of())
                        .build())
                .toList();

        RoleSummaryDto primaryRoleDto = roleDtos.isEmpty() ? null : roleDtos.get(0);
        if (user.getRole() != null) {
            primaryRoleDto = roleDtos.stream()
                    .filter(r -> user.getRole().getName().equalsIgnoreCase(r.getName()))
                    .findFirst()
                    .orElse(primaryRoleDto);
        }

        java.util.List<String> mergedPermissions = java.util.stream.Stream.concat(
                        roleDtos.stream()
                                .flatMap(r -> r.getPermissions() != null ? r.getPermissions().stream() : java.util.stream.Stream.empty()),
                        permissionGroupDtos.stream()
                                .flatMap(g -> g.getPermissions() != null ? g.getPermissions().stream() : java.util.stream.Stream.empty()))
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        boolean canAccessAdmin = roleDtos.stream().anyMatch(RoleSummaryDto::isCanAccessAdmin)
                || permissionGroupDtos.stream().anyMatch(PermissionGroupSummaryDto::isCanAccessAdmin);

        return UserSummaryDto.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .emailVerified(user.isEmailVerified())
                .cpf(user.getCpf())
                .birthDate(user.getBirthDate())
                .phone(user.getPhone())
                .avatarUrl(user.getAvatarUrl())
                .role(primaryRoleDto)
                .roles(roleDtos)
                .permissionGroups(permissionGroupDtos)
                .permissions(mergedPermissions)
                .canAccessAdmin(canAccessAdmin)
                .status(user.getStatus())
                .mustChangePassword(user.isMustChangePassword())
                .isActive(user.isActive())
                .isSocio(user.isSocio())
                .eleventicketsId(user.getEleventicketsId())
                .socioPlanName(user.getSocioPlanName())
                .socioStatus(user.getSocioStatus())
                .socioSyncMode(user.getSocioSyncMode())
                .socioSince(user.getSocioSince())
                .socioLastSyncedAt(user.getSocioLastSyncedAt())
                .phones(user.getPhones())
                .addresses(user.getAddresses())
                .preferences(user.getPreferences())
                .pendingChanges(user.getPendingChanges())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
