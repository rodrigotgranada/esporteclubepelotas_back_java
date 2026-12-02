package com.esporteclubepelotas.api.modules.role.repository;

import com.esporteclubepelotas.api.modules.role.entity.PermissionGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PermissionGroupRepository extends JpaRepository<PermissionGroup, String> {
    List<PermissionGroup> findAllByOrderByLabelAsc();
    Optional<PermissionGroup> findByName(String name);
}
