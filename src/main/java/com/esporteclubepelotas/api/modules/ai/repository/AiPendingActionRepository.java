package com.esporteclubepelotas.api.modules.ai.repository;

import com.esporteclubepelotas.api.modules.ai.entity.AiPendingAction;
import com.esporteclubepelotas.api.modules.ai.entity.AiPendingActionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AiPendingActionRepository extends JpaRepository<AiPendingAction, UUID> {
    Page<AiPendingAction> findByStatusOrderByCreatedAtDesc(AiPendingActionStatus status, Pageable pageable);
    Page<AiPendingAction> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
