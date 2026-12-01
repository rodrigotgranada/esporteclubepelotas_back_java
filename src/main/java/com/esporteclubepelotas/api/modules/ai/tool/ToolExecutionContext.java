package com.esporteclubepelotas.api.modules.ai.tool;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class ToolExecutionContext {
    String traceId;
    String userId;
    boolean adminPrivileges;
}
