package com.esporteclubepelotas.api.modules.emailsetting.repository;

import com.esporteclubepelotas.api.modules.emailsetting.entity.EmailDeliveryLog;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailDeliveryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EmailDeliveryLogRepository extends JpaRepository<EmailDeliveryLog, UUID> {
    Page<EmailDeliveryLog> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<EmailDeliveryLog> findByStatusOrderByCreatedAtDesc(EmailDeliveryStatus status, Pageable pageable);
    long countByStatus(EmailDeliveryStatus status);
}
