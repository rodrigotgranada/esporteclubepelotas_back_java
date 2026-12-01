package com.esporteclubepelotas.api.modules.ai.tool;

public class ToolValidationException extends RuntimeException {

    public ToolValidationException(String message) {
        super(message);
    }

    public ToolValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
