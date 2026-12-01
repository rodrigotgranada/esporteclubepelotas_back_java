package com.esporteclubepelotas.api.modules.ai.tool;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class ToolRegistryAndValidator {

    private final Validator validator;
    private final ObjectMapper strictObjectMapper;
    private final Map<String, AgentTool<?>> registry = new ConcurrentHashMap<>();

    public ToolRegistryAndValidator(
            Validator validator,
            ObjectMapper objectMapper,
            List<AgentTool<?>> tools
    ) {
        this.validator = validator;
        this.strictObjectMapper = objectMapper.copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
        if (tools != null) {
            for (AgentTool<?> tool : tools) {
                registry.put(tool.name(), tool);
            }
        }
    }

    public List<String> listAvailableToolNames(boolean adminPrivileges) {
        return registry.values().stream()
                .filter(tool -> adminPrivileges || !tool.requiresAdminPrivileges())
                .map(AgentTool::name)
                .sorted()
                .toList();
    }

    public List<String> listAvailableToolDescriptions(boolean adminPrivileges) {
        return registry.values().stream()
                .filter(tool -> adminPrivileges || !tool.requiresAdminPrivileges())
                .sorted(java.util.Comparator.comparing(AgentTool::name))
                .map(AgentTool::descriptionForLlm)
                .toList();
    }

    public Map<String, Object> validateAndExecute(
            String toolName,
            Map<String, Object> rawArguments,
            ToolExecutionContext context
    ) {
        AgentTool<?> tool = registry.get(toolName);
        if (tool == null) {
            throw new ToolValidationException("Tool não registrada ou não permitida: " + toolName);
        }
        if (tool.requiresAdminPrivileges() && !context.isAdminPrivileges()) {
            throw new ToolValidationException("Tool '" + toolName + "' exige privilégio administrativo.");
        }
        return invokeTyped(tool, rawArguments != null ? rawArguments : Map.of(), context);
    }

    private <A> Map<String, Object> invokeTyped(
            AgentTool<A> tool,
            Map<String, Object> rawArguments,
            ToolExecutionContext context
    ) {
        A dto;
        try {
            dto = strictObjectMapper.convertValue(rawArguments, tool.argumentsType());
        } catch (IllegalArgumentException ex) {
            throw new ToolValidationException(
                    "Schema de argumentos inválido para tool '" + tool.name() + "': " + ex.getMessage(), ex
            );
        }

        if (dto == null) {
            throw new ToolValidationException("Argumentos nulos para tool '" + tool.name() + "'.");
        }

        Set<ConstraintViolation<A>> violations = validator.validate(dto);
        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw new ToolValidationException(
                    "Validação de schema falhou para tool '" + tool.name() + "': " + details
            );
        }

        return tool.execute(dto, context);
    }
}
