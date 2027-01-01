package com.esporteclubepelotas.api.modules.audit.aspect;

import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.audit.annotation.AuditLog;
import com.esporteclubepelotas.api.modules.audit.entity.AuditLogEntry;
import com.esporteclubepelotas.api.modules.audit.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditLogAspect {

    private final AuditLogService auditLogService;

    @Around("@annotation(auditLog)")
    public Object handleAuditLog(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        Object result = joinPoint.proceed();

        try {
            AuditLogEntry.AuditLogEntryBuilder builder = AuditLogEntry.builder()
                    .module(auditLog.module())
                    .action(auditLog.action());

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
                builder.actorId(principal.getId())
                        .actorEmail(principal.getEmail())
                        .actorName(principal.getName())
                        .actorRole(principal.getRole());
            } else if (auth != null && auth.isAuthenticated()) {
                builder.actorEmail(auth.getName());
            }

            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                // Usa getRemoteAddr() resolvido pelo container (forward-headers-strategy), evitando forja de X-Forwarded-For
                String ip = request.getRemoteAddr();
                builder.ipAddress(ip);
                builder.userAgent(request.getHeader("User-Agent"));
            }

            Object[] args = joinPoint.getArgs();
            String resolvedEntityId = extractEntityIdFromArgs(args);
            if (resolvedEntityId == null) {
                resolvedEntityId = extractEntityIdFromResult(result);
            }
            if (resolvedEntityId != null) {
                builder.entityId(truncate(resolvedEntityId, 100));
            }

            String details = auditLog.description();
            if (details == null || details.isBlank()) {
                details = "Método " + joinPoint.getSignature().getName() + " executado com sucesso.";
            }
            builder.details(details);

            auditLogService.recordLogAsync(builder.build());
        } catch (Exception e) {
            log.warn("Erro silencioso ao capturar audit log no Aspect: {}", e.getMessage());
        }

        return result;
    }

    private String extractEntityIdFromArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        for (Object arg : args) {
            if (arg instanceof java.util.UUID uuid) {
                return uuid.toString();
            }
            if (arg instanceof String str) {
                String trimmed = str.trim();
                if (trimmed.isEmpty()
                        || trimmed.length() > 100
                        || trimmed.startsWith("{")
                        || trimmed.startsWith("[")) {
                    continue;
                }
                if (trimmed.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
                        || trimmed.matches("^[a-zA-Z0-9._-]{4,100}$") && trimmed.contains("-")) {
                    return trimmed;
                }
            }
        }
        return null;
    }

    private String extractEntityIdFromResult(Object result) {
        Object body = result;
        if (result instanceof org.springframework.http.ResponseEntity<?> responseEntity) {
            body = responseEntity.getBody();
        }
        if (body == null || body instanceof String || body instanceof java.util.Map<?, ?>) {
            return null;
        }
        try {
            var method = body.getClass().getMethod("getId");
            Object id = method.invoke(body);
            if (id != null) {
                String str = id.toString().trim();
                if (!str.isEmpty() && str.length() <= 100) {
                    return str;
                }
            }
        } catch (Exception ignored) {
            // DTO sem método getId() não precisa popular entityId
        }
        return null;
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}

