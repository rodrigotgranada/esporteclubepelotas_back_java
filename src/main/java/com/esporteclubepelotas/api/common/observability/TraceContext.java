package com.esporteclubepelotas.api.common.observability;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;

import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public final class TraceContext {

    public static final String TRACE_ID_KEY = "traceId";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";

    private static final Pattern SAFE_TRACE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{4,64}$");

    private TraceContext() {
    }

    public static String resolveOrGenerate(HttpServletRequest request) {
        if (request != null) {
            String candidate = firstNonBlank(
                    request.getHeader(HEADER_TRACE_ID),
                    request.getHeader(HEADER_CORRELATION_ID)
            );
            if (candidate != null && SAFE_TRACE_PATTERN.matcher(candidate.trim()).matches()) {
                return candidate.trim();
            }
        }
        return UUID.randomUUID().toString();
    }

    public static String currentOrNew() {
        String current = MDC.get(TRACE_ID_KEY);
        if (current != null && !current.isBlank()) {
            return current;
        }
        return UUID.randomUUID().toString();
    }

    public static String currentTraceId() {
        return MDC.get(TRACE_ID_KEY);
    }

    public static void runWithTraceId(String traceId, Runnable action) {
        String previous = MDC.get(TRACE_ID_KEY);
        String effective = (traceId != null && !traceId.isBlank()) ? traceId : UUID.randomUUID().toString();
        try {
            MDC.put(TRACE_ID_KEY, effective);
            action.run();
        } finally {
            if (previous != null) {
                MDC.put(TRACE_ID_KEY, previous);
            } else {
                MDC.remove(TRACE_ID_KEY);
            }
        }
    }

    public static <T> T supplyWithTraceId(String traceId, Supplier<T> supplier) {
        String previous = MDC.get(TRACE_ID_KEY);
        String effective = (traceId != null && !traceId.isBlank()) ? traceId : UUID.randomUUID().toString();
        try {
            MDC.put(TRACE_ID_KEY, effective);
            return supplier.get();
        } finally {
            if (previous != null) {
                MDC.put(TRACE_ID_KEY, previous);
            } else {
                MDC.remove(TRACE_ID_KEY);
            }
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        if (b != null && !b.isBlank()) return b;
        return null;
    }
}
