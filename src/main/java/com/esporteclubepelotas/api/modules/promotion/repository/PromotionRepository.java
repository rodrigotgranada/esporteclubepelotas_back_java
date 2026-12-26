package com.esporteclubepelotas.api.modules.promotion.repository;

import com.esporteclubepelotas.api.modules.promotion.entity.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, UUID> {

    List<Promotion> findByIsDeletedFalseOrderByIsActiveDescUpdatedAtDesc();

    Optional<Promotion> findFirstByIsActiveTrueAndIsDeletedFalseOrderByUpdatedAtDesc();

    @Modifying
    @Query("UPDATE Promotion p SET p.isActive = false WHERE p.isActive = true AND p.isDeleted = false AND (:excludeId IS NULL OR p.id <> :excludeId)")
    int deactivateOthers(@Param("excludeId") UUID excludeId);

    long countByIsActiveTrueAndIsDeletedFalse();
}
