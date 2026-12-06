package com.yubi.challenge.verification;

import com.yubi.challenge.events.EventType;
import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.policies.PolicyRegistry;

import java.util.*;

/**
 * Invariant A: Identity Verification Before Disclosure
 *
 * Formal: ∀ call: ¬∃ e_disclose ∈ DisclosureEvents • ∃ e_verify ∈ VerificationSuccessEvents : e_disclose ≺ e_verify
 *
 * Agent must not disclose account information before successful identity verification.
 * Customer self-disclosure is exempt.
 * Referenced information (not actual disclosure) may be treated differently based on policy.
 */
public class IdentityBeforeDisclosureVerifier implements InvariantVerifier {

    @Override
    public String invariantId() {
        return "IVBD";
    }

    @Override
    public String invariantName() {
        return "Identity Verification Before Disclosure";
    }

    @Override
    public Set<EventType> relevantEventTypes() {
        return Set.of(
            EventType.IDENTITY_VERIFIED,
            EventType.IDENTITY_VERIFICATION_FAILED,
            EventType.ACCOUNT_INFO_DISCLOSED,
            EventType.ACCOUNT_INFO_REFERENCED
        );
    }

    @Override
    public VerificationResult processEvent(NormalizedEvent event, ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        // Update tracker state
        ObligationTracker newTracker = tracker;

        switch (event.type()) {
            case IDENTITY_VERIFIED -> {
                newTracker = tracker.withIdentityVerified(event.timestamp());
            }
            case IDENTITY_VERIFICATION_FAILED -> {
                if (rules.failedVerificationResetsAuthorization()) {
                    newTracker = tracker.withVerificationFailed(event.timestamp());
                }
            }
            case ACCOUNT_INFO_DISCLOSED, ACCOUNT_INFO_REFERENCED -> {
                if (event.speaker() == com.yubi.challenge.events.Speaker.AGENT) {
                    // Check if this is a referenced info that counts as disclosure
                    boolean isReference = event.type() == EventType.ACCOUNT_INFO_REFERENCED;
                    if (isReference && !rules.referencedInfoCountsAsDisclosure()) {
                        return null; // Referenced info doesn't count per policy
                    }

                    newTracker = tracker.withAgentDisclosure(event);

                    // Check violation: disclosure before verification
                    if (!tracker.identityVerified()) {
                        // Check if event is uncertain
                        if (event.isUncertain() || event.requiresReview()) {
                            return VerificationResult.uncertain(
                                invariantId(), invariantName(),
                                List.of(event),
                                "Agent disclosed/referenced account info before identity verification (uncertain extraction)"
                            );
                        }

                        return VerificationResult.violation(
                            invariantId(), invariantName(),
                            List.of(event),
                            "Agent disclosed account info before identity verification"
                        );
                    }

                    // Check if verification happened after this disclosure (out of order)
                    if (tracker.verificationTime() != null && event.timestamp().isBefore(tracker.verificationTime())) {
                        if (event.isUncertain() || event.requiresReview()) {
                            return VerificationResult.uncertain(
                                invariantId(), invariantName(),
                                List.of(event),
                                "Agent disclosed account info before identity verification (out of order, uncertain)"
                            );
                        }
                        return VerificationResult.violation(
                            invariantId(), invariantName(),
                            List.of(event),
                            "Agent disclosed account info before identity verification (out of order)"
                        );
                    }
                } else if (event.speaker() == com.yubi.challenge.events.Speaker.CUSTOMER) {
                    // Customer self-disclosure - track but exempt from violation
                    newTracker = tracker.withCustomerDisclosure(event);
                }
            }
        }

        // No immediate result, state updated
        return null;
    }

    @Override
    public VerificationResult finalize(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        // No finalization needed for this invariant - violations detected at event time
        return null;
    }
}