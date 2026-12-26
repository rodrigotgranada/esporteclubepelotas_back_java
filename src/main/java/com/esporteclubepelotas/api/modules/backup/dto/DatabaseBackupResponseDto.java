package com.esporteclubepelotas.api.modules.backup.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DatabaseBackupResponseDto {
    private String recipientEmail;
    private String filename;
    private long sizeBytes;
    private String provider;
    private Instant executedAt;
    private String message;
}
