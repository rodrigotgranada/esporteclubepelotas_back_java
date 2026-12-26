package com.esporteclubepelotas.api.modules.systemmodule.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UpdateSystemModuleAccessDto {

    private Boolean isActive;

    @Builder.Default
    private List<RoleGrantDto> roleGrants = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RoleGrantDto {
        private String roleId;
        private Boolean canAccessAdmin;

        @Builder.Default
        private List<String> actions = new ArrayList<>();
    }
}
