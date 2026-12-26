package com.esporteclubepelotas.api.modules.dashboard.controller;

import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.dashboard.dto.AdminDashboardSummaryDto;
import com.esporteclubepelotas.api.modules.dashboard.service.AdminDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/dashboard")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("isAuthenticated() && principal.canAccessAdmin")
@Tag(name = "Dashboard Administrativo", description = "Métricas consolidadas do portal para a gestão")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/summary")
    @Operation(summary = "Retorna resumo consolidado do portal respeitando visibilidade por role")
    public ResponseEntity<AdminDashboardSummaryDto> getSummary(@CurrentUser UserPrincipal principal) {
        return ResponseEntity.ok(adminDashboardService.getSummary(principal));
    }
}
