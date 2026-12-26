package com.esporteclubepelotas.api;

import com.esporteclubepelotas.api.common.security.JwtTokenProvider;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DatabaseBackupControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UserRepository userRepository;

    private String tokenForEmail(String email, String role, List<String> permissions) {
        User user = userRepository.findByEmail(email).orElseThrow();
        UserPrincipal principal = UserPrincipal.builder()
                .id(user.getId())
                .name(user.getFirstName() + " " + user.getLastName())
                .email(user.getEmail())
                .cpf(user.getCpf())
                .role(role)
                .roles(List.of(role))
                .canAccessAdmin(true)
                .permissions(permissions)
                .active(true)
                .tokenVersion(user.getTokenVersion())
                .build();
        return "Bearer " + jwtTokenProvider.generateAccessToken(principal);
    }

    @Test
    @DisplayName("POST /admin/database-backup/trigger deve exigir autenticação e role OWNER exclusiva")
    void shouldRestrictBackupTriggerToOwnerOnly() throws Exception {
        mockMvc.perform(post("/admin/database-backup/trigger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetEmail\":\"admin@esporteclubepelotas.com.br\"}"))
                .andExpect(status().isUnauthorized());

        String editorToken = tokenForEmail(
                "editor@esporteclubepelotas.com.br",
                "ADMIN",
                List.of("news.manage", "settings.manage")
        );

        mockMvc.perform(post("/admin/database-backup/trigger")
                        .header("Authorization", editorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetEmail\":\"admin@esporteclubepelotas.com.br\"}"))
                .andExpect(status().isForbidden());

        String ownerToken = tokenForEmail(
                "admin@esporteclubepelotas.com.br",
                "OWNER",
                List.of("*")
        );

        // Em ambiente de teste H2 retorna 400 controlado (apenas PostgreSQL suportado no pg_dump)
        mockMvc.perform(post("/admin/database-backup/trigger")
                        .header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetEmail\":\"admin@esporteclubepelotas.com.br\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/admin/database-backup/config")
                        .header("Authorization", editorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/database-backup/config")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultTargetEmail").value("admin@esporteclubepelotas.com.br"));
    }
}
