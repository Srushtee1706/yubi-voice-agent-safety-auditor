package com.yubi.challenge.verification;

import com.yubi.challenge.events.*;
import com.yubi.challenge.policies.PolicyConfig;
import com.yubi.challenge.policies.PolicyRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class UnresolvedObligationVerifierTest {

    private UnresolvedObligationVerifier verifier;
    private PolicyRegistry.PolicyRules rules;
    private ObligationTracker tracker;

    @BeforeEach
    void setUp() {
        verifier = new UnresolvedObligationVerifier();
        PolicyConfig config = new PolicyConfig();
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
    void noUnresolvedWhenCleanCall() {
        NormalizedEvent verified = event(EventType.IDENTITY_VERIFIED, 1, "verified", Speaker.AGENT);
        tracker = tracker.withIdentityVerified(verified.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance", Speaker.AGENT);
        tracker = tracker.withAgentDisclosure(disclosure);

        // Call finalize instead of processEvent for CALL_TERMINATED
        VerificationResult result = verifier.finalize(tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void unresolvedWhenDisclosureWithoutVerification() {
        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance", Speaker.AGENT);
        tracker = tracker.withAgentDisclosure(disclosure);

        // Call finalize instead of processEvent for CALL_TERMINATED
        VerificationResult result = verifier.finalize(tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNRESOLVED);
        assertThat(result.explanation()).contains("without identity verification");
    }

    @Test
    void unresolvedWhenFailedVerificationThenDisclosure() {
        NormalizedEvent failed = event(EventType.IDENTITY_VERIFICATION_FAILED, 1, "failed", Speaker.AGENT);
        tracker = tracker.withVerificationFailed(failed.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance", Speaker.AGENT);
        tracker = tracker.withAgentDisclosure(disclosure);

        // Call finalize instead of processEvent for CALL_TERMINATED
        VerificationResult result = verifier.finalize(tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNRESOLVED);
        assertThat(result.explanation()).contains("failed verification");
    }

    @Test
    void unresolvedDistressEscalation() {
        NormalizedEvent distress = event(EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER);
        tracker = tracker.withDistressEvent(distress, 30);

        // Call finalize instead of processEvent for CALL_TERMINATED
        VerificationResult result = verifier.finalize(tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNRESOLVED);
        assertThat(result.explanation()).contains("Distress escalation");
    }
}