package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.match.entity.Match;
import com.esporteclubepelotas.api.modules.match.repository.MatchRepository;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class BuscarProximoJogoTool implements AgentTool<BuscarProximoJogoTool.Args> {

    private static final DateTimeFormatter BRT_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'BRT'").withZone(ZoneId.of("America/Sao_Paulo"));

    private final MatchRepository matchRepository;

    @NoArgsConstructor
    public static class Args {
    }

    @Override
    public String name() {
        return "buscarProximoJogo";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public String descriptionForLlm() {
        return "buscarProximoJogo({}): Retorna data, horário, adversário, estádio e campeonato do próximo jogo oficial.";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        Optional<Match> nextOpt = matchRepository.findNextMatch(Instant.now());
        Map<String, Object> result = new HashMap<>();
        if (nextOpt.isEmpty()) {
            result.put("found", false);
            result.put("message", "Não há próximo jogo futuro cadastrado em campeonatos ativos no momento.");
            return result;
        }

        Match match = nextOpt.get();
        result.put("found", true);
        result.put("matchId", match.getId().toString());
        result.put("opponentName", match.getOpponentName());
        result.put("championshipName", match.getChampionship().getName());
        result.put("roundName", match.getRoundName());
        result.put("stadiumName", match.getStadiumName());
        result.put("homeAway", match.getHomeAway().name());
        result.put("status", match.getStatus().name());
        result.put("matchDateUtc", match.getMatchDate().toString());
        result.put("matchDateBrt", BRT_FORMATTER.format(match.getMatchDate()));
        if (match.getBroadcastChannel() != null) {
            result.put("broadcastChannel", match.getBroadcastChannel());
        }
        return result;
    }
}
