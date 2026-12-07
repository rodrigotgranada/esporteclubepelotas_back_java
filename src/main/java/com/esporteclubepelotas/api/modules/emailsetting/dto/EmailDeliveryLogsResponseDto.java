package com.esporteclubepelotas.api.modules.emailsetting.dto;

import com.esporteclubepelotas.api.modules.emailsetting.model.EmailDeliveryStatus;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class EmailDeliveryLogsResponseDto {
    private List<EmailDeliveryLogItemDto> items;
    private long total;
    private int page;
    private int limit;
    private int totalPages;
    private long totalSent;
    private long totalFailed;
    private long totalMocked;

    @Data
    @Builder
    public static class EmailDeliveryLogItemDto {
        private String id;
        private String templateType;
        private String recipientMasked;
        private String subject;
        private EmailProviderType provider;
        private EmailDeliveryStatus status;
        private String errorMessage;
        private Instant createdAt;
    }
}
