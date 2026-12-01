package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.membership.entity.MembershipPlan;
import com.esporteclubepelotas.api.modules.membership.repository.MembershipPlanRepository;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class BuscarPlanosSocioTool implements AgentTool<BuscarPlanosSocioTool.Args> {

    private final MembershipPlanRepository membershipPlanRepository;

    @NoArgsConstructor
    public static class Args {
    }

    @Override
    public String name() {
        return "buscarPlanosSocio";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public String descriptionForLlm() {
        return "buscarPlanosSocio({}): Lista planos de sócio-torcedor ativos com valores, periodicidade e vantagens.";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        List<MembershipPlan> plans = membershipPlanRepository.findAllActivePlans();
        Map<String, Object> result = new HashMap<>();
        if (plans == null || plans.isEmpty()) {
            result.put("found", false);
            result.put("message", "Nenhum plano de sócio ativo encontrado no momento.");
            return result;
        }

        List<Map<String, Object>> serialized = plans.stream()
                .map(plan -> {
                    Map<String, Object> item = new HashMap<>();
                    item.put("name", plan.getName());
                    item.put("priceBrl", plan.getPrice());
                    item.put("billingPeriod", plan.getBillingPeriod());
                    item.put("description", plan.getDescription());
                    item.put("advantages", plan.getAdvantages());
                    item.put("highlighted", plan.isHighlighted());
                    return item;
                })
                .toList();

        result.put("found", true);
        result.put("count", serialized.size());
        result.put("plans", serialized);
        return result;
    }
}
