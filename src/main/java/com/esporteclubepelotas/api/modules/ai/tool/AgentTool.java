package com.esporteclubepelotas.api.modules.ai.tool;

import java.util.Map;

public interface AgentTool<A> {

    String name();

    Class<A> argumentsType();

    default boolean requiresAdminPrivileges() {
        return false;
    }

    default String descriptionForLlm() {
        return name() + "()";
    }

    Map<String, Object> execute(A arguments, ToolExecutionContext context);
}
