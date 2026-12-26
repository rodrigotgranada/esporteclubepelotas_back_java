package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.modules.auth.dto.LoginRequestDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
public class MultiRoleRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private JsonNode loginAndGetRoot(String identifier, String password) throws Exception {
        LoginRequestDto loginDto = LoginRequestDto.builder()
                .cpf(identifier)
                .password(password)
                .build();

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginDto)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Multi-Role: Usuário [USER, HISTORY] acessa História/Timeline, exibe canAccessAdmin=true e é bloqueado (403) nos demais módulos")
    void testMultiRoleAssignmentAndSectorAccess() throws Exception {
        JsonNode ownerLogin = loginAndGetRoot("admin@esporteclubepelotas.com.br", "admin123");
        String ownerToken = ownerLogin.get("accessToken").asText();
        assertThat(ownerLogin.get("user").get("canAccessAdmin").asBoolean()).isTrue();

        // 1. Verificar que USER puro tem canAccessAdmin = false
        JsonNode fanLogin = loginAndGetRoot("torcedor@esporteclubepelotas.com.br", "admin123");
        String fanId = fanLogin.get("user").get("id").asText();
        assertThat(fanLogin.get("user").get("canAccessAdmin").asBoolean()).isFalse();

        // 2. Buscar roles e localizar HISTORY + USER
        MvcResult rolesResult = mockMvc.perform(get("/admin/roles")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode rolesNode = objectMapper.readTree(rolesResult.getResponse().getContentAsString());
        String userRoleId = null;
        String historyRoleId = null;
        for (JsonNode r : rolesNode) {
            if ("USER".equalsIgnoreCase(r.get("name").asText())) userRoleId = r.get("id").asText();
            if ("HISTORY".equalsIgnoreCase(r.get("name").asText())) historyRoleId = r.get("id").asText();
        }
        assertThat(userRoleId).isNotBlank();
        assertThat(historyRoleId).isNotBlank();

        // 3. OWNER atribui pool de roles [USER, HISTORY] ao usuário torcedor
        mockMvc.perform(patch("/users/admin/" + fanId + "/role")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("roleIds", List.of(userRoleId, historyRoleId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canAccessAdmin").value(true))
                .andExpect(jsonPath("$.roles.length()").value(2));

        // 4. Novo login deve trazer múltiplas roles e canAccessAdmin=true
        JsonNode multiRoleLogin = loginAndGetRoot("torcedor@esporteclubepelotas.com.br", "admin123");
        String fanMultiToken = multiRoleLogin.get("accessToken").asText();
        assertThat(multiRoleLogin.get("user").get("canAccessAdmin").asBoolean()).isTrue();

        // 5. Permitido em Timeline/História, bloqueado (403) em Users, News e Roles
        mockMvc.perform(get("/timeline/admin/categories")
                        .header("Authorization", "Bearer " + fanMultiToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + fanMultiToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/news/admin")
                        .header("Authorization", "Bearer " + fanMultiToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/roles")
                        .header("Authorization", "Bearer " + fanMultiToken))
                .andExpect(status().isForbidden());

        // 6. Reverter usuário para apenas [USER] para manter estado limpo para outros testes
        mockMvc.perform(patch("/users/admin/" + fanId + "/role")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("roleIds", List.of(userRoleId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canAccessAdmin").value(false))
                .andExpect(jsonPath("$.roles.length()").value(1));

        // 7. Re-verificação: usuário agora sem HISTORY recebe 403 no Timeline
        JsonNode revertedLogin = loginAndGetRoot("torcedor@esporteclubepelotas.com.br", "admin123");
        mockMvc.perform(get("/timeline/admin/categories")
                        .header("Authorization", "Bearer " + revertedLogin.get("accessToken").asText()))
                .andExpect(status().isForbidden());
    }
}
