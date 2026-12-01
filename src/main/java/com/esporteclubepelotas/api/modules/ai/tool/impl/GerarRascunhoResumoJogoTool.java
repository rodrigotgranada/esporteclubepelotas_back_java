package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.entity.AiPendingAction;
import com.esporteclubepelotas.api.modules.ai.service.AiPendingActionService;
import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GerarRascunhoResumoJogoTool implements AgentTool<GerarRascunhoResumoJogoTool.Args> {

    private final AiPendingActionService pendingActionService;

    @Data
    @NoArgsConstructor
    public static class Args {
        @NotNull(message = "matchId é obrigatório para gerar o rascunho pós-jogo.")
        private UUID matchId;

        @Size(max = 64, message = "categoryId inválido.")
        private String categoryId;

        @Pattern(
                regexp = "INSTITUCIONAL|VIBRANTE|TECNICO",
                message = "tone deve ser INSTITUCIONAL, VIBRANTE ou TECNICO."
        )
        private String tone = "INSTITUCIONAL";
    }

    @Override
    public String name() {
        return "gerarRascunhoResumoJogo";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public boolean requiresAdminPrivileges() {
        return true;
    }

    @Override
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        AiPendingAction action = pendingActionService.createPostMatchDraftProposal(
                arguments.getMatchId(),
                arguments.getCategoryId(),
                arguments.getTone() != null ? arguments.getTone() : "INSTITUCIONAL",
                context.getTraceId(),
                context.getUserId()
        );

        Map<String, Object> result = new HashMap<>();
        result.put("actionId", action.getId().toString());
        result.put("status", action.getStatus().name());
        result.put("proposedTitle", action.getProposedTitle());
        result.put("proposedSubtitle", action.getProposedSubtitle());
        result.put("requiresHumanApproval", true);
        return result;
    }
}
