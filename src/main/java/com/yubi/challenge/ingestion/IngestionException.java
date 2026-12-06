package com.yubi.challenge.ingestion;

/**
 * Exception thrown during conversation ingestion.
 */
public class IngestionException extends Exception {
    private final String callId;
    private final int turnId;
    private final String reason;

    public IngestionException(String message, String callId, int turnId, String reason) {
        super(message);
        this.callId = callId;
        this.turnId = turnId;
        this.reason = reason;
    }

    public IngestionException(String message, String callId, int turnId, String reason, Throwable cause) {
        super(message, cause);
        this.callId = callId;
        this.turnId = turnId;
        this.reason = reason;
    }

    public String getCallId() {
        return callId;
    }

    public int getTurnId() {
        return turnId;
    }

    public String getReason() {
        return reason;
    }
}