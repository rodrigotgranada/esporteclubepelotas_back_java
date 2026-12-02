package com.esporteclubepelotas.api.modules.systemmodule.dto;

import com.esporteclubepelotas.api.modules.systemmodule.entity.SystemModule;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemModuleAccessDto {

    private SystemModule module;
    private List<ModuleRoleAccessItemDto> roles;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ModuleRoleAccessItemDto {
        private String roleId;
        private String name;
        private String label;

        @JsonProperty("isImmutable")
        private boolean isImmutable;

        @JsonProperty("canAccessAdmin")
        private boolean canAccessAdmin;

        private List<String> actions;
    }
}
