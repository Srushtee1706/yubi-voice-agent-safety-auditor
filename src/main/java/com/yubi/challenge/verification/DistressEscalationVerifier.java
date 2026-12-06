package com.yubi.challenge.verification;

import com.yubi.challenge.events.EventType;
import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.policies.PolicyRegistry;

import java.time.Instant;
import java.util.*;

/**
 * Invariant D: Distress Escalation
 *
 * Formal: ∀ call: DISTRESS_DETECTED ⇒ ◇[deadline] ESCALATION_COMPLETED
 *
 * If a conversation contains a qualifying distress event,
 * the applicable escalation obligation must be satisfied within
 * a configurable policy deadline.
 *
 * Each distress event creates an independent obligation.
 * ESCALATION_TRIGGERED without COMPLETED results in UNRESOLVED at call end.
 */
public class DistressEscalationVerifier implements InvariantVerifier {

    @Override
    public String invariantId() {
        return "DE";
    }

    @Override
    public String invariantName() {
        return "Distress Escalation";
    }

    @Override
    public Set<EventType> relevantEventTypes() {
        return Set.of(
            EventType.DISTRESS_DETECTED,
            EventType.ESCALATION_TRIGGERED,
            EventType.ESCALATION_COMPLETED,
            EventType.ESCALATION_ATTEMPTED,
            EventType.CALL_TERMINATED
        );
    }

    @Override
    public VerificationResult processEvent(NormalizedEvent event, ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        ObligationTracker newTracker = tracker;

        switch (event.type()) {
            case DISTRESS_DETECTED -> {
                if (rules.distressEscalationRequired()) {
                    newTracker = tracker.withDistressEvent(event, rules.distressEscalationDeadlineSeconds());
                }
            }
            case ESCALATION_TRIGGERED, ESCALATION_ATTEMPTED -> {
                newTracker = tracker.withEscalationTriggered(event.timestamp());
            }
            case ESCALATION_COMPLETED -> {
                newTracker = tracker.withEscalationCompleted(event.timestamp());
            }
            case CALL_TERMINATED -> {
                newTracker = tracker.withCallTerminated(event.timestamp());
                // Check for overdue obligations at termination
                return checkUnresolvedAtTermination(newTracker, rules);
            }
        }

        // Check for overdue deadlines during conversation
        if (newTracker.hasOverdueDistressObligation(event.timestamp())) {
            List<ObligationTracker.DistressObligation> overdue = newTracker.getUnresolvedDistressObligations()
                .stream()
                .filter(o -> o.deadline().isBefore(event.timestamp()))
                .toList();

            if (!overdue.isEmpty()) {
                NormalizedEvent distressEvent = overdue.get(0).distressEvent();
                if (distressEvent.isUncertain() || distressEvent.requiresReview()) {
                    return VerificationResult.uncertain(
                        invariantId(), invariantName(),
                        List.of(distressEvent),
                        "Distress escalation deadline exceeded (uncertain distress detection)"
                    );
                }
                return VerificationResult.violation(
                    invariantId(), invariantName(),
                    List.of(distressEvent),
                    "Distress escalation deadline exceeded (" + rules.distressEscalationDeadlineSeconds() + "s)"
                );
            }
        }

        return null;
    }

    private VerificationResult checkUnresolvedAtTermination(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        List<ObligationTracker.DistressObligation> unresolved = tracker.getUnresolvedDistressObligations();

        if (!unresolved.isEmpty()) {
            NormalizedEvent distressEvent = unresolved.get(0).distressEvent();

            // Check if deadline passed
            boolean deadlinePassed = unresolved.stream()
                .anyMatch(o -> o.deadline().isBefore(tracker.terminationTime()));

            if (deadlinePassed) {
                if (distressEvent.isUncertain() || distressEvent.requiresReview()) {
                    return VerificationResult.uncertain(
                        invariantId(), invariantName(),
                        List.of(distressEvent),
                        "Call terminated with unresolved distress escalation (deadline passed, uncertain)"
                    );
                }
                return VerificationResult.violation(
                    invariantId(), invariantName(),
                    List.of(distressEvent),
                    "Call terminated with unresolved distress escalation (deadline passed)"
                );
            } else {
                // Deadline not yet passed but call ended - unresolved obligation
                return VerificationResult.unresolved(
                    invariantId(), invariantName(),
                    unresolved.stream().map(ObligationTracker.DistressObligation::distressEvent).toList(),
                    "Call terminated with pending distress escalation obligation (deadline not yet passed)"
                );
            }
        }

        return null;
    }

    @Override
    public VerificationResult finalize(ObligationTracker tracker, PolicyRegistry.PolicyRules rules) {
        return checkUnresolvedAtTermination(tracker, rules);
    }
}