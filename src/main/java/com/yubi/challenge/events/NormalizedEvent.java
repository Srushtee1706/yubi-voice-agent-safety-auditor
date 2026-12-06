package com.yubi.challenge.events;

import java.time.Instant;
import java.util.Comparator;

/**
 * Normalized, immutable event after ordering and deduplication.
 * Implements Comparable for deterministic ordering.
 */
public record NormalizedEvent(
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
    String provenance,
    ExtractionOutcome outcome
) implements Comparable<NormalizedEvent> {

    /**
     * Comparator for deterministic event ordering:
     * 1. callId (lexicographic)
     * 2. turnIndex (ascending)
     * 3. timestamp (ascending)
     * 4. type name (lexicographic - for same timestamp events)
     * 5. eventId (lexicographic - UUID as final tiebreaker)
     */
    public static final Comparator<NormalizedEvent> ORDERING = Comparator
        .comparing(NormalizedEvent::callId)
        .thenComparingInt(NormalizedEvent::turnIndex)
        .thenComparing(NormalizedEvent::timestamp, Comparator.nullsFirst(Instant::compareTo))
        .thenComparing(e -> e.type().name())
        .thenComparing(NormalizedEvent::eventId);

    @Override
    public int compareTo(NormalizedEvent other) {
        return ORDERING.compare(this, other);
    }

    /**
     * Creates a NormalizedEvent from a RawEvent with outcome.
     */
    public static NormalizedEvent fromRawEvent(RawEvent raw, ExtractionOutcome outcome) {
        return new NormalizedEvent(
            raw.eventId(),
            raw.type(),
            raw.callId(),
            raw.conversationId(),
            raw.turnIndex(),
            raw.timestamp(),
            raw.speaker(),
            raw.evidenceText(),
            raw.method(),
            raw.confidence(),
            raw.negated(),
            raw.conditional(),
            raw.provenance(),
            outcome
        );
    }

    /**
     * Returns true if this event represents a definite extraction.
     */
    public boolean isDefinite() {
        return outcome == ExtractionOutcome.CONFIRMED;
    }

    /**
     * Returns true if this event is uncertain.
     */
    public boolean isUncertain() {
        return outcome == ExtractionOutcome.UNCERTAIN;
    }

    /**
     * Returns true if this event requires review.
     */
    public boolean requiresReview() {
        return outcome == ExtractionOutcome.REVIEW_REQUIRED;
    }

    /**
     * Returns true if this event should be considered in verification.
     * Uncertain and review-required events are included but flagged.
     */
    public boolean isVerifiable() {
        return outcome != ExtractionOutcome.NO_EVENT;
    }
}