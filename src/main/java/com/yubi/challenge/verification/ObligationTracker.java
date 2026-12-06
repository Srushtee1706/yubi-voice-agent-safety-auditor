package com.yubi.challenge.verification;

import com.yubi.challenge.events.NormalizedEvent;

import java.time.Instant;
import java.util.*;

/**
 * Tracks obligations for a single call during verification.
 * Immutable - each mutation returns a new instance.
 */
public record ObligationTracker(
    // Identity verification state
    boolean identityVerified,
    boolean verificationFailed,
    Instant verificationTime,

    // Disclosure tracking
    List<NormalizedEvent> agentDisclosures,
    List<NormalizedEvent> customerDisclosures,

    // Promise tracking
    List<NormalizedEvent> promises,

    // Distress/escalation tracking
    List<DistressObligation> distressObligations,

    // Call lifecycle
    boolean callTerminated,
    Instant terminationTime
) {

    public record DistressObligation(
        NormalizedEvent distressEvent,
        Instant deadline,
        boolean escalationTriggered,
        boolean escalationCompleted,
        Instant escalationTime
    ) {}

    public static ObligationTracker initial() {
        return new ObligationTracker(
            false, false, null,
            new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(),
            new ArrayList<>(),
            false, null
        );
    }

    public ObligationTracker withIdentityVerified(Instant time) {
        return new ObligationTracker(
            true, false, time,
            agentDisclosures, customerDisclosures,
            promises, distressObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withVerificationFailed(Instant time) {
        return new ObligationTracker(
            false, true, time,
            agentDisclosures, customerDisclosures,
            promises, distressObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withAgentDisclosure(NormalizedEvent event) {
        List<NormalizedEvent> newDisclosures = new ArrayList<>(agentDisclosures);
        newDisclosures.add(event);
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            newDisclosures, customerDisclosures,
            promises, distressObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withCustomerDisclosure(NormalizedEvent event) {
        List<NormalizedEvent> newDisclosures = new ArrayList<>(customerDisclosures);
        newDisclosures.add(event);
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            agentDisclosures, newDisclosures,
            promises, distressObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withPromise(NormalizedEvent event) {
        List<NormalizedEvent> newPromises = new ArrayList<>(promises);
        newPromises.add(event);
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            agentDisclosures, customerDisclosures,
            newPromises, distressObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withDistressEvent(NormalizedEvent event, int deadlineSeconds) {
        Instant deadline = event.timestamp().plusSeconds(deadlineSeconds);
        DistressObligation obligation = new DistressObligation(event, deadline, false, false, null);
        List<DistressObligation> newObligations = new ArrayList<>(distressObligations);
        newObligations.add(obligation);
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            agentDisclosures, customerDisclosures,
            promises, newObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withEscalationTriggered(Instant time) {
        List<DistressObligation> newObligations = new ArrayList<>();
        for (DistressObligation o : distressObligations) {
            if (!o.escalationTriggered()) {
                newObligations.add(new DistressObligation(
                    o.distressEvent(), o.deadline(), true, o.escalationCompleted(), time
                ));
            } else {
                newObligations.add(o);
            }
        }
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            agentDisclosures, customerDisclosures,
            promises, newObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withEscalationCompleted(Instant time) {
        List<DistressObligation> newObligations = new ArrayList<>();
        for (DistressObligation o : distressObligations) {
            if (!o.escalationCompleted()) {
                // Allow completion even if not explicitly triggered (direct completion)
                newObligations.add(new DistressObligation(
                    o.distressEvent(), o.deadline(), true, true, time
                ));
            } else {
                newObligations.add(o);
            }
        }
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            agentDisclosures, customerDisclosures,
            promises, newObligations,
            callTerminated, terminationTime
        );
    }

    public ObligationTracker withCallTerminated(Instant time) {
        return new ObligationTracker(
            identityVerified, verificationFailed, verificationTime,
            agentDisclosures, customerDisclosures,
            promises, distressObligations,
            true, time
        );
    }

    /**
     * Returns all unresolved distress obligations.
     */
    public List<DistressObligation> getUnresolvedDistressObligations() {
        return distressObligations.stream()
            .filter(o -> !o.escalationCompleted())
            .toList();
    }

    /**
     * Returns true if any distress obligation deadline has passed.
     */
    public boolean hasOverdueDistressObligation(Instant now) {
        return distressObligations.stream()
            .anyMatch(o -> !o.escalationCompleted() && o.deadline().isBefore(now));
    }

    /**
     * Returns the earliest distress deadline.
     */
    public Optional<Instant> earliestDistressDeadline() {
        return distressObligations.stream()
            .filter(o -> !o.escalationCompleted())
            .map(DistressObligation::deadline)
            .min(Instant::compareTo);
    }
}