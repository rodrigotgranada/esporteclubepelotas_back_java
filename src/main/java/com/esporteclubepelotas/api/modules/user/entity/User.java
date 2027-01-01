package com.esporteclubepelotas.api.modules.user.entity;

import com.esporteclubepelotas.api.modules.role.entity.PermissionGroup;
import com.esporteclubepelotas.api.modules.role.entity.Role;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import com.esporteclubepelotas.api.modules.user.helper.UserHierarchyHelper;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "users")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 100)
    private String firstName;

    @Column(nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(nullable = false)
    @Builder.Default
    private boolean emailVerified = false;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    @Builder.Default
    private boolean mustChangePassword = false;

    @Column(nullable = false, unique = true, length = 20)
    private String cpf;

    private LocalDate birthDate;

    @Column(length = 20)
    private String phone;

    @Column(name = "avatar_url", columnDefinition = "TEXT")
    private String avatarUrl;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "role_id")
    private Role role;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    @Builder.Default
    private Set<Role> roles = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.EAGER)
    @BatchSize(size = 30)
    @JoinTable(
            name = "user_permission_groups",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "group_id")
    )
    @Builder.Default
    private Set<PermissionGroup> permissionGroups = new LinkedHashSet<>();

    @Transient
    public List<PermissionGroup> getEffectivePermissionGroups() {
        if (this.permissionGroups == null || this.permissionGroups.isEmpty()) {
            return List.of();
        }
        return this.permissionGroups.stream()
                .filter(g -> g != null && g.getId() != null)
                .toList();
    }

    public void assignPermissionGroups(Collection<PermissionGroup> targetGroups) {
        Set<PermissionGroup> next = new LinkedHashSet<>();
        if (targetGroups != null) {
            for (PermissionGroup g : targetGroups) {
                if (g != null) {
                    next.add(g);
                }
            }
        }
        this.permissionGroups = next;
    }

    @Transient
    public List<Role> getEffectiveRoles() {
        Map<String, Role> byKey = new LinkedHashMap<>();
        if (this.roles != null) {
            for (Role r : this.roles) {
                if (r != null && r.getName() != null) {
                    byKey.putIfAbsent(r.getName().trim().toUpperCase(), r);
                }
            }
        }
        if (this.role != null && this.role.getName() != null) {
            byKey.putIfAbsent(this.role.getName().trim().toUpperCase(), this.role);
        }
        return new ArrayList<>(byKey.values());
    }

    @Transient
    public List<String> getEffectiveRoleNames() {
        List<String> names = getEffectiveRoles().stream()
                .map(r -> UserHierarchyHelper.normalizeRoleName(r.getName()))
                .distinct()
                .toList();
        return names.isEmpty() ? List.of("USER") : names;
    }

    public void assignRoles(Collection<Role> targetRoles) {
        Set<Role> next = new LinkedHashSet<>();
        if (targetRoles != null) {
            for (Role r : targetRoles) {
                if (r != null) {
                    next.add(r);
                }
            }
        }
        this.roles = next;
        this.role = next.stream()
                .max((a, b) -> Integer.compare(
                        UserHierarchyHelper.getRoleLevel(a.getName()),
                        UserHierarchyHelper.getRoleLevel(b.getName())
                ))
                .orElse(null);
    }

    public void replaceMembershipRole(Role oldMembershipRole, Role newMembershipRole) {
        Set<Role> current = new LinkedHashSet<>(getEffectiveRoles());
        if (oldMembershipRole != null) {
            current.removeIf(r -> r.getName() != null && r.getName().equalsIgnoreCase(oldMembershipRole.getName()));
        }
        if (newMembershipRole != null) {
            current.add(newMembershipRole);
        }
        assignRoles(current);
    }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private UserStatus status = UserStatus.PENDING;

    @Column(nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @Column(nullable = false)
    @Builder.Default
    private int failedLoginAttempts = 0;

    private Instant lockoutUntil;

    @Column(length = 100)
    private String resetPasswordToken;

    private Instant resetPasswordExpires;

    @Column(length = 10)
    private String verificationCode;

    private Instant verificationCodeExpires;

    @Column(name = "token_version", nullable = false, columnDefinition = "integer default 1")
    @Builder.Default
    private int tokenVersion = 1;

    // --- Quadro Social / ElevenTickets ---
    @Column(name = "eleventickets_id", length = 50)
    private String eleventicketsId;

    @Column(name = "is_socio", nullable = false)
    @Builder.Default
    private boolean isSocio = false;

    @Column(name = "socio_plan_name", length = 100)
    private String socioPlanName;

    @Column(name = "socio_status", length = 30)
    @Builder.Default
    private String socioStatus = "INACTIVE";

    @Column(name = "socio_sync_mode", nullable = false, length = 30)
    @Builder.Default
    private String socioSyncMode = "AUTO";

    @Column(name = "socio_override_reason", columnDefinition = "TEXT")
    private String socioOverrideReason;

    @Column(name = "socio_override_at")
    private Instant socioOverrideAt;

    @Column(name = "socio_since")
    private LocalDate socioSince;

    @Column(name = "socio_last_synced_at")
    private Instant socioLastSyncedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Builder.Default
    private List<PhoneItem> phones = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Builder.Default
    private List<AddressItem> addresses = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Builder.Default
    private UserPreferences preferences = new UserPreferences();

    @JdbcTypeCode(SqlTypes.JSON)
    @Builder.Default
    private List<PendingChangeItem> pendingChanges = new ArrayList<>();

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null || this.id.isBlank()) {
            this.id = UUID.randomUUID().toString();
        }
        if (this.cpf != null) {
            this.cpf = this.cpf.replaceAll("[^0-9]", "");
        }
        if (this.phones == null) {
            this.phones = new ArrayList<>();
        }
        if (this.addresses == null) {
            this.addresses = new ArrayList<>();
        }
        if (this.preferences == null) {
            this.preferences = new UserPreferences();
        }
        if (this.pendingChanges == null) {
            this.pendingChanges = new ArrayList<>();
        }
        if (this.socioSyncMode == null || this.socioSyncMode.isBlank()) {
            this.socioSyncMode = "AUTO";
        }
    }
}
