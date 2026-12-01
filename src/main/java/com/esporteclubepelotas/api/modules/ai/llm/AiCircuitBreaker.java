package com.esporteclubepelotas.api.modules.ai.llm;

import com.esporteclubepelotas.api.modules.ai.config.AiAssistantProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

@Slf4j
@Component
public class AiCircuitBreaker {

    public enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final AiAssistantProperties properties;
    private final AtomicReference<State> state = new AtomicReference<>(State.CLOSED);
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    private final AtomicReference<Instant> openedUntil = new AtomicReference<>(Instant.EPOCH);

    public AiCircuitBreaker(AiAssistantProperties properties) {
        this.properties = properties;
    }

    public <T> T execute(Supplier<T> supplier) {
        State current = evaluateState();
        if (current == State.OPEN) {
            throw new AiProviderUnavailableException("Circuit Breaker OPEN: provedor de IA temporariamente isolado.");
        }

        try {
            T result = supplier.get();
            onSuccess();
            return result;
        } catch (RuntimeException ex) {
            onFailure(ex);
            throw ex;
        }
    }

    public State getState() {
        return evaluateState();
    }

    public void reset() {
        consecutiveFailures.set(0);
        openedUntil.set(Instant.EPOCH);
        state.set(State.CLOSED);
    }

    private State evaluateState() {
        State current = state.get();
        if (current == State.OPEN && Instant.now().isAfter(openedUntil.get())) {
            state.compareAndSet(State.OPEN, State.HALF_OPEN);
            return state.get();
        }
        return current;
    }

    private void onSuccess() {
        consecutiveFailures.set(0);
        state.set(State.CLOSED);
    }

    private void onFailure(RuntimeException ex) {
        int threshold = Math.max(1, properties.getCircuitBreakerFailureThreshold());
        int failures = consecutiveFailures.incrementAndGet();
        if (state.get() == State.HALF_OPEN || failures >= threshold) {
            int openSeconds = Math.max(1, properties.getCircuitBreakerOpenSeconds());
            openedUntil.set(Instant.now().plusSeconds(openSeconds));
            state.set(State.OPEN);
            log.warn("[AiCircuitBreaker] Circuito aberto por {}s após {} falha(s) consecutiva(s): {}",
                    openSeconds, failures, ex.getMessage());
        }
    }
}
