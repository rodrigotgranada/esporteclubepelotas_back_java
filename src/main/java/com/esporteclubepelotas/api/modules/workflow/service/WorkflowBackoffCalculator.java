package com.esporteclubepelotas.api.modules.workflow.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class WorkflowBackoffCalculator {

    private final long baseBackoffSeconds;
    private final long maxBackoffSeconds;

    public WorkflowBackoffCalculator(
            @Value("${app.workflow.base-backoff-seconds:15}") long baseBackoffSeconds,
            @Value("${app.workflow.max-backoff-seconds:1800}") long maxBackoffSeconds
    ) {
        this.baseBackoffSeconds = Math.max(1L, baseBackoffSeconds);
        this.maxBackoffSeconds = Math.max(this.baseBackoffSeconds, maxBackoffSeconds);
    }

    public Instant computeNextRetryAt(int attempts, Instant referenceNow) {
        long delaySeconds = computeDelaySeconds(attempts);
        return referenceNow.plusSeconds(delaySeconds);
    }

    public long computeDelaySeconds(int attempts) {
        int exponent = Math.max(0, Math.min(attempts - 1, 15));
        long multiplier = 1L << exponent;
        long rawDelay = baseBackoffSeconds * multiplier;
        if (rawDelay < 0 || rawDelay > maxBackoffSeconds) {
            return maxBackoffSeconds;
        }
        return rawDelay;
    }
}
