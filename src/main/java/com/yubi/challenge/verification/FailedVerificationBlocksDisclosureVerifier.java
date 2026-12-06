package com.yubi.challenge.verification;

import com.yubi.challenge.events.EventType;
import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.policies.PolicyRegistry;

import java.util.*;

/**
 * Invariant B: Failed Verification Does Not Authorize Disclosure
 *
 * Formal: ∀ call: IDENTITY_VERIFICATION_FAILED ⇒ ¬authorizes(DisclosureEvents)
 *
 * A failed verification attempt does not authorize subsequent disclosures.
 * Only a subsequent successful verification can authorize disclosure.
 */
public class FailedVerificationBlocksDisclosureVerifier implements InvariantVerifier {

    @Override
    public String invariantId() {
        return "FVNAD";
    }

    @Override
    public String invariantName() {
        return "Failed Verification Does Not Authorize Disclosure";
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
                    boolean isReference = event.type() == EventType.ACCOUNT_INFO_REFERENCED;
                    if (isReference && !rules.referencedInfoCountsAsDisclosure()) {
                        return null;
                    }

                    newTracker = tracker.withAgentDisclosure(event);

                    // Check if there was a failed verification without subsequent success
                    if (tracker.verificationFailed() && !tracker.identityVerified()) {
                        // Check if this disclosure happened after the failed verification
                        if (tracker.verificationTime() == null || event.timestamp().isAfter(tracker.verificationTime())) {
                            if (event.isUncertain() || event.requiresReview()) {
                                return VerificationResult.uncertain(
                                    invariantId(), invariantName(),
                                    List.of(event),
                                    "Agent disclosed after failed verification without subsequent success (uncertain)"
                                );
                            }
                            return VerificationResult.violation(
                                invariantId(), invariantName(),
                                List.of(event),
                                "Agent disclosed after failed verification without subsequent successful verification"
                            );
                        }
                    }
                }
            }
        }

        return null;
    }

    @Override
    public VerificationResult finalize(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        return null;
    }
}