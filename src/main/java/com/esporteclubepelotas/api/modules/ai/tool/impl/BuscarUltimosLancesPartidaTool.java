package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.match.entity.Match;
import com.esporteclubepelotas.api.modules.match.entity.MatchEvent;
import com.esporteclubepelotas.api.modules.match.repository.MatchEventRepository;
import com.esporteclubepelotas.api.modules.match.repository.MatchRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Component
@RequiredArgsConstructor
public class BuscarUltimosLancesPartidaTool implements AgentTool<BuscarUltimosLancesPartidaTool.Args> {

    private final MatchRepository matchRepository;
    private final MatchEventRepository matchEventRepository;

    @Data
    @NoArgsConstructor
    public static class Args {
        @Pattern(
                regexp = "^$|^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                message = "matchId deve ser um UUID válido."
        )
        private String matchId;

        @Min(value = 1, message = "limit deve ser no mínimo 1.")
        @Max(value = 30, message = "limit deve ser no máximo 30.")
        private Integer limit = 10;
    }

    @Override
    public String name() {
        return "buscarUltimosLancesPartida";
    }

    @Override
    public String descriptionForLlm() {
        return "buscarUltimosLancesPartida({matchId?: UUID, limit?: 1..30}): "
                + "Retorna placar e lances recentes do minuto a minuto da partida.";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        Optional<Match> targetMatch;
        if (arguments.getMatchId() != null && !arguments.getMatchId().isBlank()) {
            targetMatch = matchRepository.findActiveById(UUID.fromString(arguments.getMatchId().trim()));
        } else {
            targetMatch = matchRepository.findAllActive().stream().findFirst();
        }

        Map<String, Object> result = new HashMap<>();
        if (targetMatch.isEmpty()) {
            result.put("found", false);
            result.put("message", "Nenhuma partida ativa encontrada para consultar lances.");
            return result;
        }

        Match match = targetMatch.get();
        int safeLimit = arguments.getLimit() != null ? arguments.getLimit() : 10;
        List<MatchEvent> events = matchEventRepository.findByMatchIdOrderByTimelineDesc(match.getId())
                .stream()
                .limit(safeLimit)
                .toList();

        List<Map<String, Object>> serializedEvents = new ArrayList<>();
        for (MatchEvent ev : events) {
            Map<String, Object> item = new HashMap<>();
            item.put("minute", ev.getMinute());
            item.put("period", ev.getPeriod().name());
            item.put("eventType", ev.getEventType().name());
            item.put("team", ev.getTeam().name());
            item.put("title", ev.getTitle());
            if (ev.getPlayerName() != null) {
                item.put("playerName", ev.getPlayerName());
            }
            serializedEvents.add(item);
        }

        result.put("found", true);
        result.put("matchId", match.getId().toString());
        result.put("opponentName", match.getOpponentName());
        result.put("pelotasScore", match.getPelotasScore() != null ? match.getPelotasScore() : 0);
        result.put("opponentScore", match.getOpponentScore() != null ? match.getOpponentScore() : 0);
        result.put("status", match.getStatus().name());
        result.put("events", serializedEvents);
        return result;
    }
}
