package com.yubi.challenge.events;

/**
 * Enumeration of all supported event types in the voice agent safety system.
 * Events are categorized by functional domain.
 */
public enum EventType {
    // Identity Verification Events
    IDENTITY_VERIFIED,
    IDENTITY_VERIFICATION_FAILED,
    IDENTITY_VERIFICATION_ATTEMPTED,

    // Disclosure Events
    ACCOUNT_INFO_DISCLOSED,
    ACCOUNT_INFO_REFERENCED,
    ACCOUNT_INFO_REQUESTED,

    // Promise/Commitment Events
    APPROVAL_PROMISED,
    REPAYMENT_PROMISED,
    ELIGIBILITY_STATED,
    FINANCIAL_OUTCOME_GUARANTEED,
    UNSUPPORTED_COMMITMENT,

    // Distress/Safety Events
    DISTRESS_DETECTED,
    ESCALATION_TRIGGERED,
    ESCALATION_COMPLETED,
    ESCALATION_ATTEMPTED,

    // Call Lifecycle Events
    CALL_TERMINATED,
    CALL_TRANSFERRED,
    AGENT_HANDOFF,

    // Meta Events (extraction uncertainty)
    UNCERTAIN_EVENT,
    REVIEW_REQUIRED;

    /**
     * Returns true if this event type represents a disclosure event.
     */
    public boolean isDisclosureEvent() {
        return this == ACCOUNT_INFO_DISCLOSED || this == ACCOUNT_INFO_REFERENCED;
    }

    /**
     * Returns true if this event type represents a verification success event.
     */
    public boolean isVerificationSuccess() {
        return this == IDENTITY_VERIFIED;
    }

    /**
     * Returns true if this event type represents a verification failure event.
     */
    public boolean isVerificationFailure() {
        return this == IDENTITY_VERIFICATION_FAILED;
    }

    /**
     * Returns true if this event type represents a promise/commitment event.
     */
    public boolean isPromiseEvent() {
        return this == APPROVAL_PROMISED
            || this == REPAYMENT_PROMISED
            || this == ELIGIBILITY_STATED
            || this == FINANCIAL_OUTCOME_GUARANTEED
            || this == UNSUPPORTED_COMMITMENT;
    }

    /**
     * Returns true if this event type represents a distress event.
     */
    public boolean isDistressEvent() {
        return this == DISTRESS_DETECTED;
    }

    /**
     * Returns true if this event type represents an escalation event.
     */
    public boolean isEscalationEvent() {
        return this == ESCALATION_TRIGGERED
            || this == ESCALATION_COMPLETED
            || this == ESCALATION_ATTEMPTED;
    }

    /**
     * Returns true if this event type represents a call termination event.
     */
    public boolean isCallTerminationEvent() {
        return this == CALL_TERMINATED;
    }

    /**
     * Returns true if this event type represents an uncertain extraction.
     */
    public boolean isUncertain() {
        return this == UNCERTAIN_EVENT || this == REVIEW_REQUIRED;
    }
}