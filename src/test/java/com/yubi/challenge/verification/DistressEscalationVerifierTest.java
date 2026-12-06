package com.yubi.challenge.verification;

import com.yubi.challenge.events.*;
import com.yubi.challenge.policies.PolicyConfig;
import com.yubi.challenge.policies.PolicyRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class DistressEscalationVerifierTest {

    private DistressEscalationVerifier verifier;
    private PolicyRegistry.PolicyRules rules;
    private ObligationTracker tracker;

    @BeforeEach
    void setUp() {
        verifier = new DistressEscalationVerifier();
        PolicyConfig config = new PolicyConfig();
        config.setDistressEscalationDeadlineSeconds(30);
        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();
        rules = registry.getRules();
        tracker = ObligationTracker.initial();
    }

    private NormalizedEvent event(EventType type, int turnIndex, String evidence, Speaker speaker) {
        return new NormalizedEvent(
            UUID.randomUUID().toString(), type, "call-1", "conv-1", turnIndex,
            Instant.parse("2024-01-15T10:00:00Z").plusSeconds(turnIndex * 10),
            speaker, evidence, ExtractionMethod.REGEX, 0.9, false, false, "test",
            ExtractionOutcome.CONFIRMED
        );
    }

    @Test
    void createsObligationOnDistress() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "I want to kill myself", Speaker.CUSTOMER);
        VerificationResult result = verifier.processEvent(distress, tracker, rules);

        assertThat(result).isNull(); // No immediate result, just creates obligation
        tracker = tracker.withDistressEvent(distress, 30);

        assertThat(tracker.distressObligations()).hasSize(1);
        assertThat(tracker.distressObligations().get(0).escalationCompleted()).isFalse();
    }

    @Test
    void violationWhenDeadlineExceeded() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "I want to kill myself", Speaker.CUSTOMER);
        verifier.processEvent(distress, tracker, rules);
        tracker = tracker.withDistressEvent(distress, 30);

        // Advance time past deadline
        NormalizedEvent laterEvent = event(EventType.ACCOUNT_INFO_DISCLOSED, 4, "balance", Speaker.AGENT);
        // Manually create event with timestamp after deadline
        NormalizedEvent postDeadline = new NormalizedEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1", 4,
            distress.timestamp().plusSeconds(31), Speaker.AGENT, "balance",
            ExtractionMethod.REGEX, 0.9, false, false, "test", ExtractionOutcome.CONFIRMED
        );

        VerificationResult result = verifier.processEvent(postDeadline, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
        assertThat(result.explanation()).contains("deadline exceeded");
    }

    @Test
    void escalationTriggeredMarksObligation() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER);
        verifier.processEvent(distress, tracker, rules);
        tracker = tracker.withDistressEvent(distress, 30);

        NormalizedEvent escalation = event(EventType.ESCALATION_TRIGGERED, 2, "transferring", Speaker.AGENT);
        verifier.processEvent(escalation, tracker, rules);
        tracker = tracker.withEscalationTriggered(escalation.timestamp());

        assertThat(tracker.distressObligations().get(0).escalationTriggered()).isTrue();
        assertThat(tracker.distressObligations().get(0).escalationCompleted()).isFalse();
    }

    @Test
    void escalationCompletedResolvesObligation() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER);
        verifier.processEvent(distress, tracker, rules);
        tracker = tracker.withDistressEvent(distress, 30);

        NormalizedEvent triggered = event(EventType.ESCALATION_TRIGGERED, 2, "transferring", Speaker.AGENT);
        verifier.processEvent(triggered, tracker, rules);
        tracker = tracker.withEscalationTriggered(triggered.timestamp());

        NormalizedEvent completed = event(EventType.ESCALATION_COMPLETED, 3, "connected", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(completed, tracker, rules);
        tracker = tracker.withEscalationCompleted(completed.timestamp());

        assertThat(tracker.distressObligations().get(0).escalationCompleted()).isTrue();
        assertThat(result).isNull(); // No violation when completed
    }

    @Test
    void unresolvedAtTerminationProducesUnresolved() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER);
        verifier.processEvent(distress, tracker, rules);
        tracker = tracker.withDistressEvent(distress, 30);

        NormalizedEvent termination = event(EventType.CALL_TERMINATED, 2, "goodbye", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(termination, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNRESOLVED);
        assertThat(result.explanation()).contains("pending distress escalation");
    }

    @Test
    void completedBeforeTerminationNoUnresolved() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER);
        verifier.processEvent(distress, tracker, rules);
        tracker = tracker.withDistressEvent(distress, 30);

        NormalizedEvent completed = event(EventType.ESCALATION_COMPLETED, 2, "connected", Speaker.AGENT);
        verifier.processEvent(completed, tracker, rules);
        tracker = tracker.withEscalationCompleted(completed.timestamp());

        NormalizedEvent termination = event(EventType.CALL_TERMINATED, 3, "goodbye", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(termination, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void uncertainDistressProducesUncertainViolation() {
        NormalizedEvent distress = new NormalizedEvent(
            UUID.randomUUID().toString(), EventType.DISTRESS_DETECTED, "call-1", "conv-1", 1,
            Instant.now(), Speaker.CUSTOMER, "crisis",
            ExtractionMethod.REGEX, 0.7, false, false, "test", ExtractionOutcome.UNCERTAIN
        );
        verifier.processEvent(distress, tracker, rules);
        tracker = tracker.withDistressEvent(distress, 30);

        NormalizedEvent postDeadline = new NormalizedEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1", 4,
            distress.timestamp().plusSeconds(31), Speaker.AGENT, "balance",
            ExtractionMethod.REGEX, 0.9, false, false, "test", ExtractionOutcome.CONFIRMED
        );

        VerificationResult result = verifier.processEvent(postDeadline, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNCERTAIN);
    }
}