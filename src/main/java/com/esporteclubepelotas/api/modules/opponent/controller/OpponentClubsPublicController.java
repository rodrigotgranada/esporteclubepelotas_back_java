package com.esporteclubepelotas.api.modules.opponent.controller;

import com.esporteclubepelotas.api.modules.opponent.dto.OpponentClubResponse;
import com.esporteclubepelotas.api.modules.opponent.service.OpponentClubService;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/opponents/public")
@RequiredArgsConstructor
public class OpponentClubsPublicController {

    private final OpponentClubService clubService;
    private final SystemModuleService systemModuleService;

    @GetMapping
    public ResponseEntity<List<OpponentClubResponse>> getAll(@RequestParam(required = false) String query) {
        if (!systemModuleService.isModuleActive("clubs") || !systemModuleService.isModuleActive("matches")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(clubService.findAll(query));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OpponentClubResponse> getById(@PathVariable UUID id) {
        systemModuleService.requireModuleActive("clubs", "Clubes Adversários");
        return ResponseEntity.ok(clubService.findById(id));
    }
}

