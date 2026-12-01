package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.stadium.entity.StadiumInfo;
import com.esporteclubepelotas.api.modules.stadium.repository.StadiumRepository;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class BuscarInfoEstadioTool implements AgentTool<BuscarInfoEstadioTool.Args> {

    private final StadiumRepository stadiumRepository;

    @NoArgsConstructor
    public static class Args {
    }

    @Override
    public String name() {
        return "buscarInfoEstadio";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public String descriptionForLlm() {
        return "buscarInfoEstadio({}): Retorna dados oficiais do Estádio Boca do Lobo "
                + "(título, endereço completo, capacidade, data de inauguração, dimensões do gramado e link do mapa).";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        Optional<StadiumInfo> stadiumOpt = stadiumRepository.findById(1L)
                .or(() -> stadiumRepository.findAll().stream().findFirst());

        Map<String, Object> result = new HashMap<>();
        if (stadiumOpt.isEmpty() || Boolean.FALSE.equals(stadiumOpt.get().getIsActive())) {
            result.put("found", false);
            result.put("message", "Informações oficiais do Estádio Boca do Lobo indisponíveis no momento.");
            return result;
        }

        StadiumInfo stadium = stadiumOpt.get();
        result.put("found", true);
        result.put("title", stadium.getTitle());
        result.put("subtitle", stadium.getSubtitle());
        result.put("address", stadium.getAddress());
        result.put("capacity", stadium.getCapacity());
        result.put("inaugurationDate", stadium.getInaugurationDate());
        result.put("pitchDimensions", stadium.getPitchDimensions());
        result.put("mapsDirectUrl", stadium.getMapsDirectUrl());
        result.put("storyTitle", stadium.getStoryTitle());
        return result;
    }
}
