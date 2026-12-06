package com.yubi.challenge.verification;

import com.yubi.challenge.events.*;
import com.yubi.challenge.policies.PolicyConfig;
import com.yubi.challenge.policies.PolicyRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class IdentityBeforeDisclosureVerifierTest {

    private IdentityBeforeDisclosureVerifier verifier;
    private PolicyRegistry.PolicyRules rules;
    private ObligationTracker tracker;

    @BeforeEach
    void setUp() {
        verifier = new IdentityBeforeDisclosureVerifier();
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

    private record UUID(String value) {
        public static UUID randomUUID() {
            return new UUID(java.util.UUID.randomUUID().toString());
        }
    }

    @Test
    void violationWhenDisclosureBeforeVerification() {
        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
        assertThat(result.explanation()).contains("before identity verification");
    }

    @Test
    void noViolationWhenVerificationBeforeDisclosure() {
        NormalizedEvent verification = event(EventType.IDENTITY_VERIFIED, 1, "verified", Speaker.AGENT);
        verifier.processEvent(verification, tracker, rules);
        tracker = tracker.withIdentityVerified(verification.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance is 50000", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void customerSelfDisclosureExempt() {
        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 1, "my balance is 50000", Speaker.CUSTOMER);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void referencedInfoViolationWhenPolicyEnabled() {
        NormalizedEvent reference = event(EventType.ACCOUNT_INFO_REFERENCED, 1, "you mentioned balance is 50000", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(reference, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void failedVerificationResetsAuthorization() {
        NormalizedEvent failed = event(EventType.IDENTITY_VERIFICATION_FAILED, 1, "failed", Speaker.AGENT);
        verifier.processEvent(failed, tracker, rules);
        tracker = tracker.withVerificationFailed(failed.timestamp());

        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance is 50000", Speaker.AGENT);
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void subsequentVerificationAfterFailureAuthorizes() {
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
    void uncertainEventProducesUncertainResult() {
        NormalizedEvent disclosure = new NormalizedEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1", 1,
            Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.7, false, false, "test",
            ExtractionOutcome.UNCERTAIN
        );
        VerificationResult result = verifier.processEvent(disclosure, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNCERTAIN);
        assertThat(result.reviewRequired()).isTrue();
    }

    @Test
    void outOfOrderDisclosureBeforeVerification() {
        // Disclosure at turn 1
        NormalizedEvent disclosure = event(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", Speaker.AGENT);
        VerificationResult result1 = verifier.processEvent(disclosure, tracker, rules);
        tracker = tracker.withAgentDisclosure(disclosure);

        // Verification at turn 2 (after disclosure)
        NormalizedEvent verification = event(EventType.IDENTITY_VERIFIED, 2, "verified", Speaker.AGENT);
        VerificationResult result2 = verifier.processEvent(verification, tracker, rules);

        assertThat(result1).isNotNull();
        assertThat(result1.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
        // Verification after doesn't fix the violation
        assertThat(result2).isNull();
    }
}