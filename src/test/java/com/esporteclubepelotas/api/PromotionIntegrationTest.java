package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.modules.auth.dto.LoginRequestDto;
import com.esporteclubepelotas.api.modules.promotion.dto.CreatePromotionDto;
import com.esporteclubepelotas.api.modules.promotion.model.PromotionClickMode;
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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class PromotionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    @DisplayName("Promoções: apenas uma promoção ativa por vez, proteção RBAC e endpoint público")
    void testPromotionsLifecycleAndSingleActiveConstraint() throws Exception {
        String adminToken = loginToken("admin@esporteclubepelotas.com.br", "admin123");
        String fanToken = loginToken("torcedor@esporteclubepelotas.com.br", "admin123");

        // 1. Torcedor sem permissão recebe 403 no endpoint admin
        mockMvc.perform(get("/admin/promotions")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isForbidden());

        // 2. Criar Promoção 1 ativa
        CreatePromotionDto promo1 = CreatePromotionDto.builder()
                .title("Feirão Sócio Áureo-Cerúleo")
                .imageUrl("https://images.unsplash.com/photo-1522778119026-d647f0596c20")
                .targetUrl("https://socio.pelotas.com.br")
                .buttonLabel("Quero ser Sócio")
                .isActive(true)
                .build();

        MvcResult res1 = mockMvc.perform(post("/admin/promotions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(promo1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isActive").value(true))
                .andReturn();
        String id1 = objectMapper.readTree(res1.getResponse().getContentAsString()).get("id").asText();

        // 3. Público deve enxergar Promoção 1
        mockMvc.perform(get("/promotions/public/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id1))
                .andExpect(jsonPath("$.title").value("Feirão Sócio Áureo-Cerúleo"));

        // 4. Criar Promoção 2 ativa (FULL_IMAGE sem botão) deve desativar Promoção 1 automaticamente
        CreatePromotionDto promo2 = CreatePromotionDto.builder()
                .title("Camisa Oficial 2026 em Promoção")
                .imageUrl("https://images.unsplash.com/photo-1574629810360-7efbbe195018")
                .targetUrl("/loja")
                .buttonLabel("Garantir Manto")
                .clickMode(PromotionClickMode.FULL_IMAGE)
                .showButton(false)
                .isActive(true)
                .build();

        MvcResult res2 = mockMvc.perform(post("/admin/promotions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(promo2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isActive").value(true))
                .andExpect(jsonPath("$.clickMode").value("FULL_IMAGE"))
                .andExpect(jsonPath("$.showButton").value(false))
                .andReturn();
        String id2 = objectMapper.readTree(res2.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/admin/promotions/" + id1)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        mockMvc.perform(get("/promotions/public/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id2))
                .andExpect(jsonPath("$.clickMode").value("FULL_IMAGE"))
                .andExpect(jsonPath("$.showButton").value(false));

        // 5. Reativar Promoção 1 via PATCH status desativa Promoção 2
        mockMvc.perform(patch("/admin/promotions/" + id1 + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isActive", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(true));

        MvcResult listRes = mockMvc.perform(get("/admin/promotions")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode listJson = objectMapper.readTree(listRes.getResponse().getContentAsString());
        int activeCount = 0;
        for (JsonNode item : listJson) {
            if (item.get("isActive").asBoolean()) activeCount++;
        }
        assertThat(activeCount).isEqualTo(1);

        // 6. Excluir ambas e confirmar 204 no público
        mockMvc.perform(delete("/admin/promotions/" + id1).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/admin/promotions/" + id2).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/promotions/public/active"))
                .andExpect(status().isNoContent());
    }
}
