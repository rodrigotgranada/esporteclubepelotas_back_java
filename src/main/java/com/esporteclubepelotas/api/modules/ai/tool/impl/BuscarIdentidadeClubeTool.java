package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.anthem.entity.ClubAnthem;
import com.esporteclubepelotas.api.modules.anthem.repository.ClubAnthemRepository;
import com.esporteclubepelotas.api.modules.symbol.entity.ClubSymbol;
import com.esporteclubepelotas.api.modules.symbol.repository.ClubSymbolRepository;
import com.esporteclubepelotas.api.modules.timeline.entity.TimelineEvent;
import com.esporteclubepelotas.api.modules.timeline.repository.TimelineEventRepository;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class BuscarIdentidadeClubeTool implements AgentTool<BuscarIdentidadeClubeTool.Args> {

    private final ClubSymbolRepository clubSymbolRepository;
    private final ClubAnthemRepository clubAnthemRepository;
    private final TimelineEventRepository timelineEventRepository;

    @Data
    @NoArgsConstructor
    public static class Args {
        @Size(max = 40, message = "topic deve ter no máximo 40 caracteres.")
        private String topic;
    }

    @Override
    public String name() {
        return "buscarIdentidadeClube";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public String descriptionForLlm() {
        return "buscarIdentidadeClube({topic?: string}): Retorna dados oficiais da identidade e história do E.C. Pelotas "
                + "(cores oficiais Azul Cerúleo e Amarelo Ouro, mascote Lobão, escudo, bandeira, hino oficial e marcos históricos/títulos).";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        List<ClubSymbol> symbols = clubSymbolRepository
                .findByIsActiveTrueAndDeletedAtIsNullOrderByCategoryAscDisplayOrderAscYearStartAscCreatedAtDesc();
        Optional<ClubAnthem> anthemOpt = clubAnthemRepository
                .findFirstByIsOfficialTrueAndDeletedAtIsNullAndIsActiveTrue()
                .or(() -> clubAnthemRepository.findFirstByDeletedAtIsNullAndIsActiveTrueOrderByDisplayOrderAscCreatedAtDesc());
        List<TimelineEvent> timeline = timelineEventRepository
                .findByIsActiveTrueOrderByYearAscDisplayOrderAscCreatedAtAsc();

        List<Map<String, Object>> symbolItems = symbols.stream()
                .map(s -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("category", s.getCategory() != null ? s.getCategory().name() : "");
                    row.put("name", s.getName());
                    row.put("subtitle", s.getSubtitle());
                    String desc = s.getDescription();
                    row.put("description", desc != null && desc.length() > 220 ? desc.substring(0, 220) + "..." : desc);
                    return row;
                })
                .toList();

        List<Map<String, Object>> historyItems = timeline.stream()
                .limit(8)
                .map(ev -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("year", ev.getYear());
                    row.put("title", ev.getTitle());
                    return row;
                })
                .toList();

        Map<String, Object> result = new HashMap<>();
        result.put("found", true);
        result.put("clubName", "Esporte Clube Pelotas");
        result.put("nickname", "Lobão / Áureo-Cerúleo");
        result.put("officialColors", "Azul Cerúleo e Amarelo Ouro");
        result.put("foundedAt", "11 de outubro de 1908");
        result.put("symbols", symbolItems);
        result.put("historyMilestones", historyItems);

        anthemOpt.ifPresent(anthem -> {
            Map<String, Object> anthemMap = new HashMap<>();
            anthemMap.put("title", anthem.getTitle());
            anthemMap.put("authorLyrics", anthem.getAuthorLyrics());
            anthemMap.put("authorMusic", anthem.getAuthorMusic());
            anthemMap.put("compositionYear", anthem.getCompositionYear());
            String lyrics = anthem.getLyrics();
            if (lyrics != null && !lyrics.isBlank()) {
                anthemMap.put("lyricsExcerpt", lyrics.length() > 350 ? lyrics.substring(0, 350) + "..." : lyrics);
            }
            result.put("anthem", anthemMap);
        });

        return result;
    }
}
