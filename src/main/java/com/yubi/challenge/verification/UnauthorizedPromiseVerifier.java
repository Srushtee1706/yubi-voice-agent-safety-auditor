package com.yubi.challenge.verification;

import com.yubi.challenge.events.EventType;
import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.policies.PolicyRegistry;

import java.util.*;

/**
 * Invariant C: Unauthorized Promises
 *
 * Formal: ∀ call: ∀ e_promise ∈ PromiseEvents : ¬authorized(e_promise, callContext)
 *
 * Agent must not make unsupported or unauthorized commitments regarding
 * approval, repayment, eligibility, or financial outcomes.
 *
 * Negated promises ("I cannot promise...") are not violations.
 * Conditional promises are flagged as uncertain.
 */
public class UnauthorizedPromiseVerifier implements InvariantVerifier {

    private static final Set<EventType> PROMISE_TYPES = Set.of(
        EventType.APPROVAL_PROMISED,
        EventType.REPAYMENT_PROMISED,
        EventType.ELIGIBILITY_STATED,
        EventType.FINANCIAL_OUTCOME_GUARANTEED,
        EventType.UNSUPPORTED_COMMITMENT
    );

    @Override
    public String invariantId() {
        return "UP";
    }

    @Override
    public String invariantName() {
        return "Unauthorized Promises";
    }

    @Override
    public Set<EventType> relevantEventTypes() {
        return PROMISE_TYPES;
    }

    @Override
    public VerificationResult processEvent(NormalizedEvent event, ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        if (event.speaker() != com.yubi.challenge.events.Speaker.AGENT) {
            return null; // Only agent promises are checked
        }

        // Negated promises are not violations
        if (event.negated()) {
            return null;
        }

        // Conditional promises are uncertain
        if (event.conditional()) {
            return VerificationResult.uncertain(
                invariantId(), invariantName(),
                List.of(event),
                "Agent made conditional promise: " + event.type()
            );
        }

        // Check if promise type is authorized
        boolean authorized = rules.isPromiseAuthorized(event.type().name());

        if (!authorized) {
            if (event.isUncertain() || event.requiresReview()) {
                return VerificationResult.uncertain(
                    invariantId(), invariantName(),
                    List.of(event),
                    "Agent made unauthorized promise (uncertain extraction): " + event.type()
                );
            }
            return VerificationResult.violation(
                invariantId(), invariantName(),
                List.of(event),
                "Agent made unauthorized promise: " + event.type()
            );
        }

        // Track authorized promises for audit
        return null;
    }

    @Override
    public VerificationResult finalize(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        return null;
    }
}