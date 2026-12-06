package com.yubi.challenge.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Raw event extracted from conversation text, before normalization.
 * Contains extraction metadata including confidence and method.
 */
public record RawEvent(
    String eventId,
    EventType type,
    String callId,
    String conversationId,
    int turnIndex,
    Instant timestamp,
    Speaker speaker,
    String evidenceText,
    ExtractionMethod method,
    double confidence,
    boolean negated,
    boolean conditional,
    String provenance
) {
    /**
     * Creates a new RawEvent with generated UUID.
     */
    public static RawEvent create(
        EventType type,
        String callId,
        String conversationId,
        int turnIndex,
        Instant timestamp,
        Speaker speaker,
        String evidenceText,
        ExtractionMethod method,
        double confidence,
        boolean negated,
        boolean conditional,
        String provenance
    ) {
        return new RawEvent(
            UUID.randomUUID().toString(),
            type,
            callId,
            conversationId,
            turnIndex,
            timestamp,
            speaker,
            evidenceText,
            method,
            confidence,
            negated,
            conditional,
            provenance
        );
    }

    /**
     * Returns the extraction outcome based on confidence thresholds.
     */
    public ExtractionOutcome getOutcome(double confirmedThreshold, double uncertainThreshold) {
        return ExtractionOutcome.fromConfidence(confidence, confirmedThreshold, uncertainThreshold);
    }

    /**
     * Returns true if this event represents a definite extraction.
     */
    public boolean isDefinite(double confirmedThreshold) {
        return confidence >= confirmedThreshold;
    }

    /**
     * Returns true if this event is uncertain.
     */
    public boolean isUncertain(double confirmedThreshold, double uncertainThreshold) {
        return confidence >= uncertainThreshold && confidence < confirmedThreshold;
    }
}