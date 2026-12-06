package com.yubi.challenge.events;

/**
 * Method used to extract an event from conversation text.
 */
public enum ExtractionMethod {
    REGEX,
    LINGUISTIC,
    CLASSIFIER,
    COMPOSITE;

    /**
     * Returns a human-readable description.
     */
    public String describe() {
        return switch (this) {
            case REGEX -> "Deterministic pattern matching";
            case LINGUISTIC -> "Linguistic rule engine (negation, conditionals, speaker role)";
            case CLASSIFIER -> "Semantic classifier";
            case COMPOSITE -> "Combined multiple methods";
        };
    }
}