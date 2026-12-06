package com.yubi.challenge.events;

/**
 * Speaker roles in a voice agent conversation.
 */
public enum Speaker {
    AGENT,
    CUSTOMER,
    SYSTEM;

    /**
     * Parses a speaker string (case-insensitive).
     */
    public static Speaker parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Speaker cannot be null");
        }
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid speaker: " + value + ". Must be AGENT, CUSTOMER, or SYSTEM");
        }
    }
}