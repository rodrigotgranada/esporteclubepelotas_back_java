package com.esporteclubepelotas.api.modules.poll.controller;

import com.esporteclubepelotas.api.common.security.CurrentUser;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.poll.dto.PollDto;
import com.esporteclubepelotas.api.modules.poll.dto.VotePollDto;
import com.esporteclubepelotas.api.modules.poll.service.PollService;
import com.esporteclubepelotas.api.modules.poll.service.PollVoterIdentityHelper;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/polls")
@RequiredArgsConstructor
@Tag(name = "Enquetes Oficiais (Público / Sócios)", description = "Votações e consultas oficiais da torcida e do quadro social")
public class PollPublicController {

    private final PollService pollService;
    private final PollVoterIdentityHelper voterIdentityHelper;
    private final SystemModuleService systemModuleService;

    @GetMapping("/active")
    @Operation(summary = "Obter a enquete oficial atualmente ativa no portal")
    public ResponseEntity<PollDto> getActivePoll(
            @CurrentUser UserPrincipal principal,
            HttpServletRequest request
    ) {
        if (!systemModuleService.isModuleActive("polls")) {
            return ResponseEntity.noContent().build();
        }
        List<String> tokenHashes = voterIdentityHelper.collectVoterTokenHashes(request);
        return pollService.getActivePoll(principal, tokenHashes)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obter dados e apuração parcial de uma enquete por ID")
    public ResponseEntity<PollDto> getById(
            @PathVariable UUID id,
            @CurrentUser UserPrincipal principal,
            HttpServletRequest request
    ) {
        systemModuleService.requireModuleActive("polls", "Enquetes da Torcida");
        List<String> tokenHashes = voterIdentityHelper.collectVoterTokenHashes(request);
        return ResponseEntity.ok(pollService.getPollById(id, principal, tokenHashes));
    }

    @PostMapping("/{id}/vote")
    @Operation(summary = "Registrar voto na enquete (Sócio autenticado ou Torcedor em enquete aberta)")
    public ResponseEntity<PollDto> vote(
            @PathVariable UUID id,
            @Valid @RequestBody VotePollDto dto,
            @CurrentUser UserPrincipal principal,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        systemModuleService.requireModuleActive("polls", "Enquetes da Torcida");

        boolean isAuthenticated = principal != null && principal.getId() != null && !principal.getId().isBlank();
        String primaryToken = isAuthenticated
                ? null
                : voterIdentityHelper.resolveOrCreateVoterToken(request, dto.getDeviceToken());
        String primaryHash = primaryToken != null ? voterIdentityHelper.hashToken(primaryToken) : null;

        List<String> candidateHashes = new ArrayList<>(voterIdentityHelper.collectVoterTokenHashes(request));
        String deviceHash = voterIdentityHelper.hashToken(dto.getDeviceToken());
        if (deviceHash != null && !candidateHashes.contains(deviceHash)) {
            candidateHashes.add(deviceHash);
        }
        if (primaryHash != null && !candidateHashes.contains(primaryHash)) {
            candidateHashes.add(primaryHash);
        }

        String ipHash = isAuthenticated ? null : voterIdentityHelper.hashIp(request);

        PollDto updated = pollService.vote(id, dto, principal, primaryHash, candidateHashes, ipHash);

        if (!isAuthenticated && primaryToken != null) {
            voterIdentityHelper.attachVoterCookie(response, primaryToken);
        }

        return ResponseEntity.ok(updated);
    }
}

