package com.esporteclubepelotas.api.modules.role.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "permission_groups")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PermissionGroup {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    @Column(nullable = false, length = 120)
    private String label;

    @Column(length = 255)
    private String description;

    @Column(name = "can_access_admin", nullable = false)
    @Builder.Default
    private boolean canAccessAdmin = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 30)
    @CollectionTable(name = "permission_group_permissions", joinColumns = @JoinColumn(name = "group_id"))
    @Column(name = "permission", length = 100)
    @Builder.Default
    private List<String> permissions = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null || this.id.isBlank()) {
            this.id = UUID.randomUUID().toString();
        }
    }
}
