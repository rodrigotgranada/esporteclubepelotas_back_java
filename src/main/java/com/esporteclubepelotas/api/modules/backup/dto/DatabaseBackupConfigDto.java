package com.esporteclubepelotas.api.modules.backup.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DatabaseBackupConfigDto {
    private String defaultTargetEmail;
    private String provider;
    private boolean onboardingMode;
}
