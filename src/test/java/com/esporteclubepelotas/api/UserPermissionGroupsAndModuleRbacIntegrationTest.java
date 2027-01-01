package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.modules.auth.dto.LoginRequestDto;
import com.esporteclubepelotas.api.modules.role.dto.CreatePermissionGroupDto;
import com.esporteclubepelotas.api.modules.role.dto.UpdatePermissionGroupDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class UserPermissionGroupsAndModuleRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private JsonNode loginAs(String identifier, String password, boolean adminPortal) throws Exception {
        LoginRequestDto dto = LoginRequestDto.builder()
                .cpf(identifier)
                .password(password)
                .adminPortal(adminPortal)
                .build();

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Grupo de Permissões vinculado ao usuário libera login /adm, leitura granular, ThemeController e revoga JWT ao editar grupo")
    void testDirectPermissionGroupBindingAndReadWriteGranularity() throws Exception {
        String ownerToken = loginAs("admin@esporteclubepelotas.com.br", "admin123", true)
                .get("accessToken").asText();

        CreatePermissionGroupDto createGroupDto = CreatePermissionGroupDto.builder()
                .name("GRUPO_ESTADIO_HISTORIA_TESTE")
                .label("Estádio + História + Elenco (Teste)")
                .description("Pacote setorial direto para usuário")
                .canAccessAdmin(true)
                .permissions(List.of("stadium.read", "stadium.update", "history.read", "football.read"))
                .build();

        MvcResult groupRes = mockMvc.perform(post("/admin/permission-groups")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createGroupDto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.canAccessAdmin").value(true))
                .andReturn();

        String groupId = objectMapper.readTree(groupRes.getResponse().getContentAsString()).get("id").asText();
        String createdUserId = null;

        try {
            String createPayload = objectMapper.writeValueAsString(Map.of(
                    "firstName", "Responsável",
                    "lastName", "Boca do Lobo",
                    "email", "estadio.grupo@ecpelotas.com.br",
                    "cpf", "55566677788",
                    "password", "SenhaForte123!",
                    "role", "USER",
                    "permissionGroupIds", List.of(groupId)
            ));

            MockMultipartFile dataPart = new MockMultipartFile(
                    "data",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    createPayload.getBytes(StandardCharsets.UTF_8)
            );

            MvcResult userRes = mockMvc.perform(multipart("/users/admin/create")
                            .file(dataPart)
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.canAccessAdmin").value(true))
                    .andExpect(jsonPath("$.permissionGroups[0].id").value(groupId))
                    .andReturn();

            createdUserId = objectMapper.readTree(userRes.getResponse().getContentAsString()).get("id").asText();

            // Usuário com role USER + Grupo Estádio/História/Elenco consegue logar via /adm/login (adminPortal=true)
            JsonNode loginNode = loginAs("estadio.grupo@ecpelotas.com.br", "SenhaForte123!", true);
            String staffToken = loginNode.get("accessToken").asText();
            assertThat(loginNode.get("user").get("canAccessAdmin").asBoolean()).isTrue();
            assertThat(loginNode.get("user").get("permissions").toString())
                    .contains("stadium.read", "stadium.update", "history.read", "football.read");

            // Estádio (read + update), História (read) e Futebol (read) funcionam no GET
            mockMvc.perform(get("/admin/stadium")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/timeline/admin")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/athletes/admin")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk());

            // Somente leitura em history/football NÃO libera escrita (POST/DELETE bloqueados com 403)
            mockMvc.perform(post("/timeline/admin")
                            .header("Authorization", "Bearer " + staffToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Teste\",\"year\":1908,\"description\":\"Desc\"}"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(delete("/athletes/admin/00000000-0000-0000-0000-000000000001")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());

            // Módulos não concedidos continuam bloqueados (403) e Dashboard oculta resumos de outros setores
            mockMvc.perform(get("/news/admin")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/users")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/admin/dashboard/summary")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.nextMatch").value(nullValue()))
                    .andExpect(jsonPath("$.portalStatus").value(nullValue()))
                    .andExpect(jsonPath("$.users").value(nullValue()));

            // Editar grupo adiciona settings.read, revoga token antigo e libera GET /themes sem liberar POST /themes
            UpdatePermissionGroupDto updateGroupDto = UpdatePermissionGroupDto.builder()
                    .permissions(List.of("stadium.read", "history.read", "settings.read"))
                    .build();

            mockMvc.perform(patch("/admin/permission-groups/" + groupId)
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateGroupDto)))
                    .andExpect(status().isOk());

            // JWT antigo foi revogado pelo tokenVersion++ ao alterar permissões do grupo
            mockMvc.perform(get("/admin/stadium")
                            .header("Authorization", "Bearer " + staffToken))
                    .andExpect(status().isUnauthorized());

            String refreshedToken = loginAs("estadio.grupo@ecpelotas.com.br", "SenhaForte123!", true)
                    .get("accessToken").asText();

            mockMvc.perform(get("/themes")
                            .header("Authorization", "Bearer " + refreshedToken))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/themes")
                            .header("Authorization", "Bearer " + refreshedToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());

            // AuditLog agora responde à permissão granular audit.read
            mockMvc.perform(get("/admin/audit-logs")
                            .header("Authorization", "Bearer " + refreshedToken))
                    .andExpect(status().isForbidden());

            // Usuário comum com Grupo de Permissões contendo users.manage NÃO pode atribuir Grupos de Permissões nem auto-elevar seu acesso
            UpdatePermissionGroupDto usersManageGroupDto = UpdatePermissionGroupDto.builder()
                    .permissions(List.of("users.read", "users.update", "users.manage", "audit.read"))
                    .build();

            mockMvc.perform(patch("/admin/permission-groups/" + groupId)
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(usersManageGroupDto)))
                    .andExpect(status().isOk());

            String userMgrToken = loginAs("estadio.grupo@ecpelotas.com.br", "SenhaForte123!", true)
                    .get("accessToken").asText();

            mockMvc.perform(get("/admin/audit-logs")
                            .header("Authorization", "Bearer " + userMgrToken))
                    .andExpect(status().isOk());

            // Tentativa de não-OWNER anexar permissionGroupIds em usuário (ou em si mesmo) deve retornar 403 Forbidden
            mockMvc.perform(patch("/users/admin/" + createdUserId)
                            .header("Authorization", "Bearer " + userMgrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"permissionGroupIds\":[]}"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(patch("/users/admin/" + createdUserId + "/role")
                            .header("Authorization", "Bearer " + userMgrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"roleIds\":[\"USER\"],\"permissionGroupIds\":[]}"))
                    .andExpect(status().isForbidden());

            // Nem mesmo o OWNER pode se auto-bloquear/excluir via /users/admin/{ownId}
            JsonNode ownerLogin = loginAs("admin@esporteclubepelotas.com.br", "admin123", true);
            String ownerId = ownerLogin.get("user").get("id").asText();
            mockMvc.perform(delete("/users/admin/" + ownerId)
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isForbidden());
        } finally {
            if (createdUserId != null) {
                mockMvc.perform(patch("/users/admin/" + createdUserId)
                                .header("Authorization", "Bearer " + ownerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"permissionGroupIds\":[]}"))
                        .andExpect(status().isOk());
                mockMvc.perform(delete("/users/admin/" + createdUserId)
                                .header("Authorization", "Bearer " + ownerToken))
                        .andExpect(status().isOk());
            }
            mockMvc.perform(delete("/admin/permission-groups/" + groupId)
                            .header("Authorization", "Bearer " + ownerToken))
                    .andExpect(status().isOk());
        }
    }
}
