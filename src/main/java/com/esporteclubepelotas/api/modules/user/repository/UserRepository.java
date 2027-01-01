package com.esporteclubepelotas.api.modules.user.repository;

import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    Optional<User> findByCpf(String cpf);

    @Query("SELECT u FROM User u WHERE u.email = :identifier OR u.cpf = :identifier")
    Optional<User> findByIdentifier(@Param("identifier") String identifier);

    Optional<User> findByResetPasswordToken(String resetPasswordToken);

    Optional<User> findByEmailAndVerificationCode(String email, String verificationCode);

    Optional<User> findByEleventicketsId(String eleventicketsId);

    boolean existsByEmail(String email);

    boolean existsByCpf(String cpf);

    long countByIsSocioTrue();

    long countByIsSocioFalseAndEleventicketsIdIsNotNull();

    long countBySocioSyncMode(String syncMode);

    Page<User> findAllByIsActiveTrue(Pageable pageable);

    @Query("SELECT u FROM User u WHERE " +
            "(:includeInactive = true OR u.isActive = true) AND " +
            "(:status IS NULL OR u.status = :status) AND " +
            "(:roleName IS NULL OR u.role.name = :roleName) AND " +
            "(:search IS NULL OR " +
            "LOWER(u.firstName) LIKE CONCAT('%', :search, '%') OR " +
            "LOWER(u.lastName) LIKE CONCAT('%', :search, '%') OR " +
            "LOWER(u.email) LIKE CONCAT('%', :search, '%') OR " +
            "u.cpf LIKE CONCAT('%', :search, '%'))")
    Page<User> findUsersWithFilters(
            @Param("search") String search,
            @Param("roleName") String roleName,
            @Param("status") UserStatus status,
            @Param("includeInactive") boolean includeInactive,
            Pageable pageable
    );

    @Query("SELECT u FROM User u WHERE " +
            "(u.isSocio = true OR u.eleventicketsId IS NOT NULL) AND " +
            "(:isSocio IS NULL OR u.isSocio = :isSocio) AND " +
            "(:status IS NULL OR u.socioStatus = :status) AND " +
            "(:syncMode IS NULL OR u.socioSyncMode = :syncMode) AND " +
            "(:search IS NULL OR " +
            "LOWER(u.firstName) LIKE CONCAT('%', :search, '%') OR " +
            "LOWER(u.lastName) LIKE CONCAT('%', :search, '%') OR " +
            "LOWER(u.email) LIKE CONCAT('%', :search, '%') OR " +
            "u.cpf LIKE CONCAT('%', :search, '%') OR " +
            "u.eleventicketsId LIKE CONCAT('%', :search, '%'))")
    Page<User> findMembersWithFilters(
            @Param("search") String search,
            @Param("isSocio") Boolean isSocio,
            @Param("status") String status,
            @Param("syncMode") String syncMode,
            Pageable pageable
    );

    @Query("SELECT DISTINCT u.id FROM User u LEFT JOIN u.roles r WHERE u.role.id IN :roleIds OR r.id IN :roleIds")
    List<String> findUserIdsByRoleIds(@Param("roleIds") Collection<String> roleIds);

    @Query("SELECT DISTINCT u.id FROM User u JOIN u.permissionGroups g WHERE g.id IN :groupIds")
    List<String> findUserIdsByPermissionGroupIds(@Param("groupIds") Collection<String> groupIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "DELETE FROM user_permission_groups WHERE group_id = :groupId", nativeQuery = true)
    void deletePermissionGroupLinks(@Param("groupId") String groupId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.tokenVersion = u.tokenVersion + 1 WHERE u.id IN :userIds")
    int incrementTokenVersionByUserIds(@Param("userIds") Collection<String> userIds);

    long countByIsActiveTrueAndStatus(UserStatus status);

    long countByStatus(UserStatus status);
}
