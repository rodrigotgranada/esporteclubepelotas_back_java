package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.modules.auth.dto.LoginRequestDto;
import com.esporteclubepelotas.api.modules.systemmodule.repository.SystemModuleRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class SystemModulePublicGuardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SystemModuleRepository systemModuleRepository;

    @Autowired(required = false)
    private CacheManager cacheManager;

    @BeforeEach
    void clearCache() {
        if (cacheManager != null) {
            cacheManager.getCacheNames().forEach(name -> {
                var c = cacheManager.getCache(name);
                if (c != null) c.clear();
            });
        }
    }

    private String loginOwner() throws Exception {
        LoginRequestDto dto = LoginRequestDto.builder()
                .cpf("admin@esporteclubepelotas.com.br")
                .password("admin123")
                .build();
        MvcResult res = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private void setModuleActive(String ownerToken, String slug, boolean isActive) throws Exception {
        var mod = systemModuleRepository.findBySlug(slug).orElseThrow();
        mockMvc.perform(patch("/admin/modules/" + mod.getId() + "/status")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":" + isActive + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(isActive));
    }

    @Test
    @DisplayName("Módulos desabilitados bloqueiam endpoints públicos e retornam 404 em detalhes")
    void testDisabledModulesBlockPublicAccess() throws Exception {
        String ownerToken = loginOwner();
        assertThat(systemModuleRepository.findBySlug("female")).isPresent();

        try {
            // Desativa módulo 'female' e 'news'
            setModuleActive(ownerToken, "female", false);
            setModuleActive(ownerToken, "news", false);

            // Listagem feminina e feed geral retornam vazios
            mockMvc.perform(get("/squads?scope=FEMALE"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isModuleActive").value(false))
                    .andExpect(jsonPath("$.data").isEmpty());

            mockMvc.perform(get("/athletes?gender=FEMALE"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isModuleActive").value(false))
                    .andExpect(jsonPath("$.data").isEmpty());

            mockMvc.perform(get("/news"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isEmpty());

            mockMvc.perform(get("/news/featured"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());

            // Desativa módulo 'stadium' -> endpoint singular retorna 404
            setModuleActive(ownerToken, "stadium", false);
            mockMvc.perform(get("/stadium"))
                    .andExpect(status().isNotFound());

            // Desativa módulo 'promotions' e 'polls' -> retornam 204 No Content
            setModuleActive(ownerToken, "promotions", false);
            mockMvc.perform(get("/promotions/public/active"))
                    .andExpect(status().isNoContent());

            setModuleActive(ownerToken, "polls", false);
            mockMvc.perform(get("/polls/active"))
                    .andExpect(status().isNoContent());

        } finally {
            setModuleActive(ownerToken, "female", true);
            setModuleActive(ownerToken, "news", true);
            setModuleActive(ownerToken, "stadium", true);
            setModuleActive(ownerToken, "promotions", true);
            setModuleActive(ownerToken, "polls", true);
        }
    }
}
