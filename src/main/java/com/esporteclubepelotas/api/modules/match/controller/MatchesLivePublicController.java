package com.esporteclubepelotas.api.modules.match.controller;

import com.esporteclubepelotas.api.modules.match.dto.MatchLiveDetailsResponse;
import com.esporteclubepelotas.api.modules.match.service.MatchLiveService;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/matches/public")
@RequiredArgsConstructor
public class MatchesLivePublicController {

    private final MatchLiveService matchLiveService;
    private final SystemModuleService systemModuleService;

    @GetMapping("/{matchIdOrSlug}/live")
    public ResponseEntity<MatchLiveDetailsResponse> getPublicLiveDetails(@PathVariable String matchIdOrSlug) {
        systemModuleService.requireModuleActive("matches", "Campeonatos & Jogos");
        return ResponseEntity.ok(matchLiveService.getLiveDetails(matchIdOrSlug));
    }
}
