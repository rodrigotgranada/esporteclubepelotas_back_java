package com.esporteclubepelotas.api.modules.workflow.exception;

public class NonRecoverableWorkflowException extends RuntimeException {

    public NonRecoverableWorkflowException(String message) {
        super(message);
    }

    public NonRecoverableWorkflowException(String message, Throwable cause) {
        super(message, cause);
    }
}
