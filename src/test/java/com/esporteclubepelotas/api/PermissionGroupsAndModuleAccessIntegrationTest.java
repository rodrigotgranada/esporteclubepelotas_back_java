package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.modules.auth.dto.LoginRequestDto;
import com.esporteclubepelotas.api.modules.role.dto.CreatePermissionGroupDto;
import com.esporteclubepelotas.api.modules.role.dto.UpdatePermissionGroupDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class PermissionGroupsAndModuleAccessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired(required = false)
    private CacheManager cacheManager;

    @BeforeEach
    void clearCachesBeforeTest() {
        if (cacheManager != null) {
            cacheManager.getCacheNames().forEach(name -> {
                var cache = cacheManager.getCache(name);
                if (cache != null) {
                    cache.clear();
                }
            });
        }
    }

    private String loginToken(String identifier, String password) throws Exception {
        LoginRequestDto loginDto = LoginRequestDto.builder()
                .cpf(identifier)
                .password(password)
                .build();

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginDto)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    @DisplayName("CRUD de Grupos de Permissões restrito ao OWNER")
    void testPermissionGroupCrud() throws Exception {
        String ownerToken = loginToken("admin@esporteclubepelotas.com.br", "admin123");
        String adminToken = loginToken("gestor@esporteclubepelotas.com.br", "admin123");

        CreatePermissionGroupDto createDto = CreatePermissionGroupDto.builder()
                .name("CUSTOM_TEST_GROUP")
                .label("Grupo Teste Setorial")
                .description("Pacote temporário de teste")
                .permissions(List.of("news.read", "news.create"))
                .build();

        // ADMIN não pode criar grupo
        mockMvc.perform(post("/admin/permission-groups")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isForbidden());

        // OWNER cria grupo
        MvcResult createRes = mockMvc.perform(post("/admin/permission-groups")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("CUSTOM_TEST_GROUP"))
                .andExpect(jsonPath("$.permissions.length()").value(2))
                .andReturn();

        String groupId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText();

        // OWNER atualiza grupo
        UpdatePermissionGroupDto updateDto = UpdatePermissionGroupDto.builder()
                .label("Grupo Atualizado")
                .permissions(List.of("news.read", "news.create", "news.update"))
                .build();

        mockMvc.perform(patch("/admin/permission-groups/" + groupId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("Grupo Atualizado"))
                .andExpect(jsonPath("$.permissions.length()").value(3));

        // OWNER exclui grupo
        mockMvc.perform(delete("/admin/permission-groups/" + groupId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Acesso granular por Módulo sincroniza Role, invalida JWT antigo e reflete em novo login")
    void testModuleGranularAccessAndTokenRevocation() throws Exception {
        String ownerToken = loginToken("admin@esporteclubepelotas.com.br", "admin123");
        String oldEditorToken = loginToken("editor@esporteclubepelotas.com.br", "admin123");

        // Descobrir módulo 'idols' e role 'EDITOR'
        MvcResult modulesRes = mockMvc.perform(get("/admin/modules")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn();

        String idolsModuleId = null;
        for (JsonNode m : objectMapper.readTree(modulesRes.getResponse().getContentAsString())) {
            if ("idols".equalsIgnoreCase(m.get("slug").asText())) {
                idolsModuleId = m.get("id").asText();
                break;
            }
        }
        assertThat(idolsModuleId).isNotBlank();

        MvcResult accessRes = mockMvc.perform(get("/admin/modules/" + idolsModuleId + "/access")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode accessNode = objectMapper.readTree(accessRes.getResponse().getContentAsString());
        String editorRoleId = null;
        boolean originalEditorAdmin = true;
        List<String> originalEditorActions = new java.util.ArrayList<>();
        for (JsonNode r : accessNode.get("roles")) {
            if ("EDITOR".equalsIgnoreCase(r.get("name").asText())) {
                editorRoleId = r.get("roleId").asText();
                originalEditorAdmin = r.path("canAccessAdmin").asBoolean(true);
                for (JsonNode actionNode : r.path("actions")) {
                    originalEditorActions.add(actionNode.asText());
                }
                break;
            }
        }
        assertThat(editorRoleId).isNotBlank();

        try {
            // OWNER concede apenas leitura (read) e atualização (update) no módulo idols para EDITOR
            Map<String, Object> payload = Map.of(
                    "isActive", true,
                    "roleGrants", List.of(Map.of(
                            "roleId", editorRoleId,
                            "canAccessAdmin", true,
                            "actions", List.of("read", "update")
                    ))
            );

            MvcResult updatedAccess = mockMvc.perform(put("/admin/modules/" + idolsModuleId + "/access")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(payload)))
                    .andExpect(status().isOk())
                    .andReturn();

            boolean verifiedEditorGrants = false;
            for (JsonNode r : objectMapper.readTree(updatedAccess.getResponse().getContentAsString()).get("roles")) {
                if (editorRoleId.equals(r.get("roleId").asText())) {
                    assertThat(r.get("actions").toString()).contains("read", "update");
                    assertThat(r.get("actions").toString()).doesNotContain("create", "delete");
                    verifiedEditorGrants = true;
                }
            }
            assertThat(verifiedEditorGrants).isTrue();

            // Token antigo do EDITOR foi revogado pelo tokenVersion++ ao tentar bater em rota autenticada
            mockMvc.perform(get("/users/me")
                            .header("Authorization", "Bearer " + oldEditorToken))
                    .andExpect(status().isUnauthorized());

            // Novo login do EDITOR traz exatamente as novas permissões sincronizadas
            LoginRequestDto editorLoginDto = LoginRequestDto.builder()
                    .cpf("editor@esporteclubepelotas.com.br")
                    .password("admin123")
                    .build();
            MvcResult freshLoginRes = mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(editorLoginDto)))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode freshLoginJson = objectMapper.readTree(freshLoginRes.getResponse().getContentAsString());
            assertThat(freshLoginJson.get("user").get("permissions").toString()).contains("idols.read", "idols.update");
            assertThat(freshLoginJson.get("user").get("permissions").toString()).doesNotContain("idols.delete");
        } finally {
            Map<String, Object> restorePayload = Map.of(
                    "isActive", true,
                    "roleGrants", List.of(Map.of(
                            "roleId", editorRoleId,
                            "canAccessAdmin", originalEditorAdmin,
                            "actions", originalEditorActions
                    ))
            );
            mockMvc.perform(put("/admin/modules/" + idolsModuleId + "/access")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(restorePayload)))
                    .andExpect(status().isOk());
        }
    }
}
