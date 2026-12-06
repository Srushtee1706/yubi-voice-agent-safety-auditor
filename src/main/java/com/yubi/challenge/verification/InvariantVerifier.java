package com.yubi.challenge.verification;

import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.events.EventType;
import com.yubi.challenge.policies.PolicyRegistry;

import java.util.Set;

/**
 * Interface for invariant verifiers.
 * Each verifier checks a specific safety invariant.
 */
public interface InvariantVerifier {

    /**
     * Unique identifier for this invariant.
     */
    String invariantId();

    /**
     * Human-readable name.
     */
    String invariantName();

    /**
     * Processes a single event, updating the obligation tracker.
     * @return verification result if the event triggers a conclusion, null otherwise
     */
    VerificationResult processEvent(NormalizedEvent event, ObligationTracker tracker, PolicyRegistry.PolicyRules rules);

    /**
     * Finalizes verification at call termination.
     * Checks for unresolved obligations.
     * @return verification result if there are unresolved obligations, null otherwise
     */
    VerificationResult finalize(ObligationTracker tracker, PolicyRegistry.PolicyRules rules);

    /**
     * Returns the event types this verifier is interested in.
     * Used for optimization.
     */
    Set<com.yubi.challenge.events.EventType> relevantEventTypes();
}