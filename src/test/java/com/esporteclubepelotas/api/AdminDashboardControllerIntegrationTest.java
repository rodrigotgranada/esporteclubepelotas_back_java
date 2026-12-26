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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminDashboardControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UserRepository userRepository;

    private String tokenForEmail(String email, String role, boolean canAccessAdmin, List<String> permissions) {
        User user = userRepository.findByEmail(email).orElseThrow();
        UserPrincipal principal = UserPrincipal.builder()
                .id(user.getId())
                .name(user.getFirstName() + " " + user.getLastName())
                .email(user.getEmail())
                .cpf(user.getCpf())
                .role(role)
                .roles(List.of(role))
                .canAccessAdmin(canAccessAdmin)
                .permissions(permissions)
                .active(true)
                .tokenVersion(user.getTokenVersion())
                .build();
        return "Bearer " + jwtTokenProvider.generateAccessToken(principal);
    }

    @Test
    @DisplayName("GET /admin/dashboard/summary deve restringir ownerSystemHealth ao OWNER e usuários/auditoria a OWNER/ADMIN")
    void shouldScopeDashboardSummaryByRole() throws Exception {
        mockMvc.perform(get("/admin/dashboard/summary"))
                .andExpect(status().isUnauthorized());

        String regularUserToken = tokenForEmail(
                "socio@esporteclubepelotas.com.br",
                "USER",
                false,
                List.of()
        );
        mockMvc.perform(get("/admin/dashboard/summary")
                        .header("Authorization", regularUserToken))
                .andExpect(status().isForbidden());

        String editorToken = tokenForEmail(
                "editor@esporteclubepelotas.com.br",
                "EDITOR",
                true,
                List.of("news.manage")
        );
        mockMvc.perform(get("/admin/dashboard/summary")
                        .header("Authorization", editorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.news").exists())
                .andExpect(jsonPath("$.heritage").exists())
                .andExpect(jsonPath("$.users").value(nullValue()))
                .andExpect(jsonPath("$.recentAuditLogs").value(nullValue()))
                .andExpect(jsonPath("$.ownerSystemHealth").value(nullValue()));

        String adminToken = tokenForEmail(
                "editor@esporteclubepelotas.com.br",
                "ADMIN",
                true,
                List.of("*")
        );
        mockMvc.perform(get("/admin/dashboard/summary")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users").exists())
                .andExpect(jsonPath("$.recentAuditLogs").isArray())
                .andExpect(jsonPath("$.ownerSystemHealth").value(nullValue()));

        String ownerToken = tokenForEmail(
                "admin@esporteclubepelotas.com.br",
                "OWNER",
                true,
                List.of("*")
        );
        mockMvc.perform(get("/admin/dashboard/summary")
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users").exists())
                .andExpect(jsonPath("$.ownerSystemHealth").exists())
                .andExpect(jsonPath("$.ownerSystemHealth.emailProvider").isString());
    }
}
