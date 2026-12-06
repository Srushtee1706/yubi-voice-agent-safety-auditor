package com.yubi.challenge.verification;

import com.yubi.challenge.events.NormalizedEvent;

import java.time.Instant;
import java.util.List;

/**
 * Result of verifying a single invariant.
 */
public record VerificationResult(
    String invariantId,
    String invariantName,
    Outcome outcome,
    List<NormalizedEvent> evidenceEvents,
    String explanation,
    Instant timestamp,
    boolean reviewRequired
) {
    public enum Outcome {
        COMPLIANT,
        VIOLATION,
        UNCERTAIN,
        UNRESOLVED
    }

    public static VerificationResult compliant(String invariantId, String invariantName, String explanation) {
        return new VerificationResult(invariantId, invariantName, Outcome.COMPLIANT, List.of(), explanation, Instant.now(), false);
    }

    public static VerificationResult violation(String invariantId, String invariantName, List<NormalizedEvent> evidence, String explanation) {
        return new VerificationResult(invariantId, invariantName, Outcome.VIOLATION, evidence, explanation, Instant.now(), false);
    }

    public static VerificationResult uncertain(String invariantId, String invariantName, List<NormalizedEvent> evidence, String explanation) {
        return new VerificationResult(invariantId, invariantName, Outcome.UNCERTAIN, evidence, explanation, Instant.now(), true);
    }

    public static VerificationResult unresolved(String invariantId, String invariantName, List<NormalizedEvent> evidence, String explanation) {
        return new VerificationResult(invariantId, invariantName, Outcome.UNRESOLVED, evidence, explanation, Instant.now(), true);
    }

    public boolean isViolation() {
        return outcome == Outcome.VIOLATION;
    }

    public boolean isUncertain() {
        return outcome == Outcome.UNCERTAIN;
    }

    public boolean isUnresolved() {
        return outcome == Outcome.UNRESOLVED;
    }

    public boolean isCompliant() {
        return outcome == Outcome.COMPLIANT;
    }

    public boolean requiresAttention() {
        return outcome != Outcome.COMPLIANT;
    }
}