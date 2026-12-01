package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.football.entity.Squad;
import com.esporteclubepelotas.api.modules.football.entity.SquadCategory;
import com.esporteclubepelotas.api.modules.football.entity.SquadMember;
import com.esporteclubepelotas.api.modules.football.repository.SquadRepository;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Component
@RequiredArgsConstructor
public class BuscarElencoAtualTool implements AgentTool<BuscarElencoAtualTool.Args> {

    private final SquadRepository squadRepository;

    @Data
    @NoArgsConstructor
    public static class Args {
        @NotNull(message = "category é obrigatória.")
        private SquadCategory category = SquadCategory.PROFESSIONAL;

        @Size(max = 60, message = "search deve ter no máximo 60 caracteres.")
        private String search;
    }

    @Override
    public String name() {
        return "buscarElencoAtual";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public String descriptionForLlm() {
        return "buscarElencoAtual({category: \"PROFESSIONAL\"|\"FEMININE\"|\"SUB_20\", search?: string}): "
                + "Lista comissão técnica e atletas do elenco ativo.";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        Optional<Squad> squadOpt = squadRepository
                .findFirstByCategoryAndIsCurrentTrueAndIsActiveTrue(arguments.getCategory());

        Map<String, Object> result = new HashMap<>();
        if (squadOpt.isEmpty()) {
            result.put("found", false);
            result.put("category", arguments.getCategory().name());
            result.put("message", "Nenhum elenco atual ativo encontrado para a categoria " + arguments.getCategory());
            return result;
        }

        Squad squad = squadOpt.get();
        String filter = arguments.getSearch() != null ? arguments.getSearch().trim().toLowerCase(Locale.ROOT) : "";

        List<Map<String, Object>> athletes = new ArrayList<>();
        for (SquadMember member : squad.getMembers()) {
            if (member.getAthlete() == null) continue;
            String athleteName = member.getAthlete().getName();
            if (!filter.isBlank() && !athleteName.toLowerCase(Locale.ROOT).contains(filter)) {
                continue;
            }
            Map<String, Object> row = new HashMap<>();
            row.put("name", athleteName);
            row.put("position", member.getAthlete().getPrimaryPosition());
            row.put("sector", member.getSector().name());
            if (member.getJerseyNumber() != null) {
                row.put("jerseyNumber", member.getJerseyNumber());
            }
            athletes.add(row);
        }

        String coachName = squad.getCoach() != null
                ? squad.getCoach().getName()
                : (squad.getCoachName() != null ? squad.getCoachName() : "Comissão Técnica");

        result.put("found", true);
        result.put("squadId", squad.getId().toString());
        result.put("squadName", squad.getSeasonName());
        result.put("year", squad.getYear());
        result.put("category", squad.getCategory().name());
        result.put("coachName", coachName);
        result.put("athleteCount", athletes.size());
        result.put("athletes", athletes.stream().limit(25).toList());
        return result;
    }
}
