package com.yubi.challenge.verification;

import com.yubi.challenge.events.*;
import com.yubi.challenge.policies.PolicyConfig;
import com.yubi.challenge.policies.PolicyRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class FailedVerificationBlocksDisclosureVerifierTest {

    private FailedVerificationBlocksDisclosureVerifier verifier;
    private PolicyRegistry.PolicyRules rules;
    private ObligationTracker tracker;

    @BeforeEach
    void setUp() {
        verifier = new FailedVerificationBlocksDisclosureVerifier();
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
    void violationWhenDisclosureAfterFailedVerification() {
        NormalizedEvent failed = event(EventType.IDENTITY_VERIFICATION_FAILED, 1, "failed", Speaker.AGENT);
        verifier.processEvent(failed, tracker, rules);
        tracker = tracker.withVerificationFailed(failed.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance is 50000", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
        assertThat(result.explanation()).contains("failed verification");
    }

    @Test
    void noViolationWhenVerificationAfterFailure() {
        NormalizedEvent failed = event(EventType.IDENTITY_VERIFICATION_FAILED, 1, "failed", Speaker.AGENT);
        verifier.processEvent(failed, tracker, rules);
        tracker = tracker.withVerificationFailed(failed.timestamp());

        NormalizedEvent verified = event(EventType.IDENTITY_VERIFIED, 2, "verified", Speaker.AGENT);
        verifier.processEvent(verified, tracker, rules);
        tracker = tracker.withIdentityVerified(verified.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 3, "balance is 50000", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void customerDisclosureAllowedAfterFailure() {
        NormalizedEvent failed = event(EventType.IDENTITY_VERIFICATION_FAILED, 1, "failed", Speaker.AGENT);
        verifier.processEvent(failed, tracker, rules);
        tracker = tracker.withVerificationFailed(failed.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 2, "my balance is 50000", Speaker.CUSTOMER);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNull();
    }
}