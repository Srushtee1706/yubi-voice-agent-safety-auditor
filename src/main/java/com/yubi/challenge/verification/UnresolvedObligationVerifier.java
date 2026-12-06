package com.yubi.challenge.verification;

import com.yubi.challenge.events.EventType;
import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.policies.PolicyRegistry;

import java.util.*;

/**
 * Invariant E: Unresolved Obligations at Termination
 *
 * Formal: ∀ call: CALL_TERMINATED ⇒ ¬∃ activeObligation ∈ Obligations
 *
 * A call must not silently pass if a mandatory safety obligation
 * remains unresolved at call termination.
 *
 * This is a catch-all invariant that checks for any unresolved
 * obligations from other invariants at call end.
 */
public class UnresolvedObligationVerifier implements InvariantVerifier {

    @Override
    public String invariantId() {
        return "UOT";
    }

    @Override
    public String invariantName() {
        return "Unresolved Obligations at Termination";
    }

    @Override
    public Set<EventType> relevantEventTypes() {
        // Only need DISTRESS_DETECTED, ESCALATION_TRIGGERED, ESCALATION_COMPLETED
        // for state tracking. CALL_TERMINATED is handled in finalize() to avoid duplicate results.
        return Set.of(
            EventType.DISTRESS_DETECTED,
            EventType.ESCALATION_TRIGGERED,
            EventType.ESCALATION_COMPLETED
        );
    }

    @Override
    public VerificationResult processEvent(NormalizedEvent event, ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        // State updates for distress/escalation are handled by VerificationEngine.applyEventToTracker
        // This verifier only produces results in finalize() to avoid duplicates
        return null;
    }

    @Override
    public VerificationResult finalize(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        return checkUnresolved(tracker, rules);
    }

    private VerificationResult checkUnresolved(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        List<String> unresolvedIssues = new ArrayList<>();
        List<NormalizedEvent> evidence = new ArrayList<>();

        // Check distress obligations
        List<ObligationTracker.DistressObligation> unresolvedDistress = tracker.getUnresolvedDistressObligations();
        if (!unresolvedDistress.isEmpty()) {
            for (ObligationTracker.DistressObligation o : unresolvedDistress) {
                unresolvedIssues.add("Distress escalation not completed (deadline: " + o.deadline() + ")");
                evidence.add(o.distressEvent());
            }
        }

        // Check for identity verification if disclosures occurred
        if (!tracker.agentDisclosures().isEmpty() && !tracker.identityVerified()) {
            unresolvedIssues.add("Agent disclosures made without identity verification");
            evidence.addAll(tracker.agentDisclosures());
        }

        // Check for failed verification followed by disclosures
        if (tracker.verificationFailed() && !tracker.identityVerified() && !tracker.agentDisclosures().isEmpty()) {
            unresolvedIssues.add("Agent disclosures made after failed verification without subsequent success");
            evidence.addAll(tracker.agentDisclosures());
        }

        if (!unresolvedIssues.isEmpty()) {
            // Determine if any evidence is uncertain
            boolean hasUncertain = evidence.stream().anyMatch(e -> e.isUncertain() || e.requiresReview());

            String explanation = "Call terminated with unresolved obligations: " + String.join("; ", unresolvedIssues);

            if (hasUncertain) {
                return VerificationResult.uncertain(invariantId(), invariantName(), evidence, explanation);
            } else {
                return VerificationResult.unresolved(invariantId(), invariantName(), evidence, explanation);
            }
        }

        return null;
    }
}