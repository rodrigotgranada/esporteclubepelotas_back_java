package com.esporteclubepelotas.api.modules.kit.controller;

import com.esporteclubepelotas.api.modules.kit.dto.ClubKitCompetitionItemResponse;
import com.esporteclubepelotas.api.modules.kit.dto.ClubKitResponse;
import com.esporteclubepelotas.api.modules.kit.service.ClubKitService;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/kits/public")
@RequiredArgsConstructor
public class ClubKitPublicController {

    private final ClubKitService kitService;
    private final SystemModuleService systemModuleService;

    @GetMapping
    public ResponseEntity<List<ClubKitResponse>> listAll() {
        if (!systemModuleService.isModuleActive("kits")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(kitService.listAllForPublic());
    }

    @GetMapping("/current")
    public ResponseEntity<List<ClubKitResponse>> listCurrent() {
        if (!systemModuleService.isModuleActive("kits")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(kitService.listCurrentKits());
    }

    @GetMapping("/competitions")
    public ResponseEntity<List<ClubKitCompetitionItemResponse>> listHistoricalCompetitions() {
        if (!systemModuleService.isModuleActive("kits")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(kitService.listHistoricalCompetitions());
    }

    @GetMapping("/historical")
    public ResponseEntity<List<ClubKitResponse>> listHistorical(
            @RequestParam(value = "competition", required = false) String competition
    ) {
        if (!systemModuleService.isModuleActive("kits")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(kitService.listHistoricalByCompetition(competition));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ClubKitResponse> getById(@PathVariable UUID id) {
        systemModuleService.requireModuleActive("kits", "Mantos & Uniformes");
        return ResponseEntity.ok(kitService.getById(id));
    }
}

