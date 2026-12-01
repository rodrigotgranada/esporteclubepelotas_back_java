package com.esporteclubepelotas.api.modules.workflow.exception;

public class RecoverableWorkflowException extends RuntimeException {

    public RecoverableWorkflowException(String message) {
        super(message);
    }

    public RecoverableWorkflowException(String message, Throwable cause) {
        super(message, cause);
    }
}
