package com.esporteclubepelotas.api.modules.role.repository;

import com.esporteclubepelotas.api.modules.role.entity.Role;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoleRepository extends JpaRepository<Role, String> {
    Optional<Role> findByName(String name);

    @EntityGraph(attributePaths = "permissions")
    Optional<Role> findWithPermissionsByName(String name);

    @EntityGraph(attributePaths = "permissions")
    Optional<Role> findWithPermissionsById(String id);

    @EntityGraph(attributePaths = "permissions")
    List<Role> findAllWithPermissionsByOrderByNameAsc();

    boolean existsByName(String name);
}

