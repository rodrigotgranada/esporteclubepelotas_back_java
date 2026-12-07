package com.esporteclubepelotas.api.modules.emailsetting.service;

import com.esporteclubepelotas.api.modules.emailsetting.dto.EmailDeliveryLogsResponseDto;
import com.esporteclubepelotas.api.modules.emailsetting.dto.EmailDeliveryLogsResponseDto.EmailDeliveryLogItemDto;
import com.esporteclubepelotas.api.modules.emailsetting.entity.EmailDeliveryLog;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailDeliveryStatus;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.repository.EmailDeliveryLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailDeliveryLogService {

    private final EmailDeliveryLogRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            String templateType,
            String recipientEmail,
            String subject,
            EmailProviderType provider,
            EmailDeliveryStatus status,
            String errorMessage
    ) {
        try {
            EmailDeliveryLog entry = EmailDeliveryLog.builder()
                    .templateType(trimMax(templateType, 50))
                    .recipientMasked(maskEmail(recipientEmail))
                    .subject(trimMax(subject != null ? subject : "(sem assunto)", 300))
                    .provider(provider != null ? provider : EmailProviderType.MOCK)
                    .status(status != null ? status : EmailDeliveryStatus.FAILED)
                    .errorMessage(trimMax(errorMessage, 2000))
                    .build();
            repository.save(entry);
        } catch (Exception ex) {
            log.debug("[EmailLog] Falha silenciosa ao gravar histórico de envio: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public EmailDeliveryLogsResponseDto listLogs(int page, int limit, String rawStatus) {
        int safePage = Math.max(1, page);
        int safeLimit = Math.min(50, Math.max(1, limit));
        Pageable pageable = PageRequest.of(safePage - 1, safeLimit);

        EmailDeliveryStatus statusFilter = parseStatus(rawStatus);
        Page<EmailDeliveryLog> paged = statusFilter != null
                ? repository.findByStatusOrderByCreatedAtDesc(statusFilter, pageable)
                : repository.findAllByOrderByCreatedAtDesc(pageable);

        List<EmailDeliveryLogItemDto> items = paged.getContent().stream()
                .map(item -> EmailDeliveryLogItemDto.builder()
                        .id(item.getId().toString())
                        .templateType(item.getTemplateType())
                        .recipientMasked(item.getRecipientMasked())
                        .subject(item.getSubject())
                        .provider(item.getProvider())
                        .status(item.getStatus())
                        .errorMessage(item.getErrorMessage())
                        .createdAt(item.getCreatedAt())
                        .build())
                .toList();

        return EmailDeliveryLogsResponseDto.builder()
                .items(items)
                .total(paged.getTotalElements())
                .page(safePage)
                .limit(safeLimit)
                .totalPages(Math.max(1, paged.getTotalPages()))
                .totalSent(repository.countByStatus(EmailDeliveryStatus.SENT))
                .totalFailed(repository.countByStatus(EmailDeliveryStatus.FAILED))
                .totalMocked(repository.countByStatus(EmailDeliveryStatus.MOCKED))
                .build();
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "***";
        String trimmed = email.trim();
        int at = trimmed.indexOf('@');
        if (at <= 1) {
            return at > 0 ? "***" + trimmed.substring(at) : "***";
        }
        String local = trimmed.substring(0, at);
        String domain = trimmed.substring(at);
        String prefix = local.substring(0, Math.min(2, local.length()));
        return prefix + "***" + domain;
    }

    private EmailDeliveryStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank() || "ALL".equalsIgnoreCase(rawStatus.trim())) {
            return null;
        }
        try {
            return EmailDeliveryStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String trimMax(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
