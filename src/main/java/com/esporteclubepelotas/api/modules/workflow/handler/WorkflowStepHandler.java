package com.esporteclubepelotas.api.modules.workflow.handler;

import com.esporteclubepelotas.api.modules.workflow.entity.WorkflowExecution;

public interface WorkflowStepHandler {

    String workflowType();

    String stepName();

    /**
     * Próxima etapa após conclusão bem-sucedida, ou null quando esta for a etapa terminal.
     */
    String nextStep();

    void execute(WorkflowExecution execution);
}
