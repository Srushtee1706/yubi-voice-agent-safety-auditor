package com.yubi.challenge.events;

/**
 * Outcome of event extraction indicating confidence level.
 * This is critical for the verification engine - uncertain events
 * are never silently treated as safe.
 */
public enum ExtractionOutcome {
    /**
     * High-confidence event extraction (above confirmed threshold).
     * Can be used directly in verification.
     */
    CONFIRMED,

    /**
     * Low-confidence event extraction (between uncertain and confirmed thresholds).
     * Creates REVIEW_REQUIRED obligation in verification.
     */
    UNCERTAIN,

    /**
     * No event detected (below uncertain threshold).
     */
    NO_EVENT,

    /**
     * Ambiguous extraction requiring human review.
     * Distinct from UNCERTAIN - indicates fundamental ambiguity.
     */
    REVIEW_REQUIRED;

    /**
     * Determines outcome from confidence score and thresholds.
     */
    public static ExtractionOutcome fromConfidence(double confidence, double confirmedThreshold, double uncertainThreshold) {
        if (confidence >= confirmedThreshold) {
            return CONFIRMED;
        } else if (confidence >= uncertainThreshold) {
            return UNCERTAIN;
        } else if (confidence > 0.0) {
            return REVIEW_REQUIRED;
        } else {
            return NO_EVENT;
        }
    }

    /**
     * Returns true if this outcome should be treated as a potential event
     * for verification purposes (i.e., not definitively absent).
     */
    public boolean isPotentialEvent() {
        return this == CONFIRMED || this == UNCERTAIN || this == REVIEW_REQUIRED;
    }

    /**
     * Returns true if this outcome represents a definite event.
     */
    public boolean isDefiniteEvent() {
        return this == CONFIRMED;
    }
}