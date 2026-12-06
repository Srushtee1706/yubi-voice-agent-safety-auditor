package com.yubi.challenge.verification;

import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.events.EventType;
import com.yubi.challenge.policies.PolicyRegistry;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Main verification engine orchestrating all invariant verifiers.
 * Processes events per-call, maintaining obligation trackers.
 */
public class VerificationEngine {

    private final List<InvariantVerifier> verifiers;
    private final PolicyRegistry policyRegistry;

    // Per-call obligation trackers
    private final Map<String, ObligationTracker> callTrackers = new ConcurrentHashMap<>();

    public VerificationEngine(List<InvariantVerifier> verifiers, PolicyRegistry policyRegistry) {
        this.verifiers = List.copyOf(verifiers);
        this.policyRegistry = policyRegistry;
    }

    /**
     * Processes a single normalized event for a call.
     * @return list of verification results (may be empty)
     */
    public List<VerificationResult> processEvent(NormalizedEvent event) {
        String callId = event.callId();

        // Get or create tracker for this call
        ObligationTracker tracker = callTrackers.computeIfAbsent(callId, k -> ObligationTracker.initial());

        PolicyRegistry.PolicyRules rules = policyRegistry.getRules();
        List<VerificationResult> results = new ArrayList<>();

        // Find relevant verifiers for this event type
        for (InvariantVerifier verifier : verifiers) {
            if (verifier.relevantEventTypes().contains(event.type())) {
                VerificationResult result = verifier.processEvent(event, tracker, rules);
                if (result != null) {
                    results.add(result);
                }
            }
        }

        // Update tracker with final state from last verifier
        // Note: In practice, we'd need to thread the tracker through all verifiers
        // For now, we re-process with updated tracker for each verifier
        ObligationTracker finalTracker = tracker;
        for (InvariantVerifier verifier : verifiers) {
            if (verifier.relevantEventTypes().contains(event.type())) {
                finalTracker = applyEventToTracker(event, finalTracker, rules);
            }
        }
        callTrackers.put(callId, finalTracker);

        return results;
    }

    /**
     * Applies an event to the tracker (state update without verification).
     */
    private ObligationTracker applyEventToTracker(NormalizedEvent event, ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        return switch (event.type()) {
            case IDENTITY_VERIFIED -> tracker.withIdentityVerified(event.timestamp());
            case IDENTITY_VERIFICATION_FAILED -> rules.failedVerificationResetsAuthorization()
                ? tracker.withVerificationFailed(event.timestamp()) : tracker;
            case ACCOUNT_INFO_DISCLOSED, ACCOUNT_INFO_REFERENCED -> {
                if (event.speaker() == com.yubi.challenge.events.Speaker.AGENT) {
                    boolean isReference = event.type() == EventType.ACCOUNT_INFO_REFERENCED;
                    if (isReference && !rules.referencedInfoCountsAsDisclosure()) {
                        yield tracker;
                    }
                    yield tracker.withAgentDisclosure(event);
                } else if (event.speaker() == com.yubi.challenge.events.Speaker.CUSTOMER) {
                    yield tracker.withCustomerDisclosure(event);
                } else {
                    yield tracker;
                }
            }
            case APPROVAL_PROMISED, REPAYMENT_PROMISED, ELIGIBILITY_STATED,
                 FINANCIAL_OUTCOME_GUARANTEED, UNSUPPORTED_COMMITMENT -> {
                if (event.speaker() == com.yubi.challenge.events.Speaker.AGENT) {
                    yield tracker.withPromise(event);
                } else {
                    yield tracker;
                }
            }
            case DISTRESS_DETECTED -> {
                if (rules.distressEscalationRequired()) {
                    yield tracker.withDistressEvent(event, rules.distressEscalationDeadlineSeconds());
                } else {
                    yield tracker;
                }
            }
            case ESCALATION_TRIGGERED, ESCALATION_ATTEMPTED -> tracker.withEscalationTriggered(event.timestamp());
            case ESCALATION_COMPLETED -> tracker.withEscalationCompleted(event.timestamp());
            case CALL_TERMINATED -> tracker.withCallTerminated(event.timestamp());
            default -> tracker;
        };
    }

    /**
     * Processes a list of events for a call.
     * @return all verification results
     */
    public List<VerificationResult> processEvents(List<NormalizedEvent> events) {
        List<VerificationResult> allResults = new ArrayList<>();
        for (NormalizedEvent event : events) {
            allResults.addAll(processEvent(event));
        }
        return allResults;
    }

    /**
     * Finalizes verification for a call (checks unresolved obligations).
     */
    public List<VerificationResult> finalizeCall(String callId) {
        ObligationTracker tracker = callTrackers.get(callId);
        if (tracker == null) {
            return List.of();
        }

        PolicyRegistry.PolicyRules rules = policyRegistry.getRules();
        List<VerificationResult> results = new ArrayList<>();

        for (InvariantVerifier verifier : verifiers) {
            VerificationResult result = verifier.finalize(tracker, rules);
            if (result != null) {
                results.add(result);
            }
        }

        return results;
    }

    /**
     * Gets the current tracker for a call.
     */
    public Optional<ObligationTracker> getTracker(String callId) {
        return Optional.ofNullable(callTrackers.get(callId));
    }

    /**
     * Resets state for a call.
     */
    public void resetCall(String callId) {
        callTrackers.remove(callId);
    }

    /**
     * Resets all state.
     */
    public void resetAll() {
        callTrackers.clear();
    }
}