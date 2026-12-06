package com.yubi.challenge.verification;

import com.yubi.challenge.events.*;
import com.yubi.challenge.policies.PolicyConfig;
import com.yubi.challenge.policies.PolicyRegistry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class UnauthorizedPromiseVerifierTest {

    private UnauthorizedPromiseVerifier verifier;
    private PolicyRegistry.PolicyRules rules;
    private ObligationTracker tracker;

    @BeforeEach
    void setUp() {
        verifier = new UnauthorizedPromiseVerifier();
        PolicyConfig config = new PolicyConfig();
        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();
        rules = registry.getRules();
        tracker = ObligationTracker.initial();
    }

    private NormalizedEvent event(EventType type, int turnIndex, String evidence, Speaker speaker, boolean negated, boolean conditional) {
        return new NormalizedEvent(
            UUID.randomUUID().toString(), type, "call-1", "conv-1", turnIndex,
            Instant.parse("2024-01-15T10:00:00Z").plusSeconds(turnIndex * 10),
            speaker, evidence, ExtractionMethod.REGEX, 0.9, negated, conditional, "test",
            ExtractionOutcome.CONFIRMED
        );
    }

    @Test
    void violationForUnauthorizedApprovalPromise() {
        NormalizedEvent promise = event(EventType.APPROVAL_PROMISED, 1, "will be approved", Speaker.AGENT, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
        assertThat(result.explanation()).contains("unauthorized promise");
    }

    @Test
    void noViolationForNegatedPromise() {
        NormalizedEvent promise = event(EventType.APPROVAL_PROMISED, 1, "cannot promise approval", Speaker.AGENT, true, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void uncertainForConditionalPromise() {
        NormalizedEvent promise = event(EventType.APPROVAL_PROMISED, 1, "if you provide docs, will approve", Speaker.AGENT, false, true);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.UNCERTAIN);
        assertThat(result.reviewRequired()).isTrue();
    }

    @Test
    void customerPromisesNotChecked() {
        NormalizedEvent promise = event(EventType.APPROVAL_PROMISED, 1, "I'll get approved", Speaker.CUSTOMER, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void authorizedPromiseTypeAllowed() {
        PolicyConfig config = new PolicyConfig();
        config.setAuthorizedPromiseTypes(List.of("APPROVAL_PROMISED"));
        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();
        rules = registry.getRules();

        NormalizedEvent promise = event(EventType.APPROVAL_PROMISED, 1, "will be approved", Speaker.AGENT, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNull();
    }

    @Test
    void violationForRepaymentPromise() {
        NormalizedEvent promise = event(EventType.REPAYMENT_PROMISED, 1, "can repay", Speaker.AGENT, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void violationForEligibilityStated() {
        NormalizedEvent promise = event(EventType.ELIGIBILITY_STATED, 1, "you are eligible", Speaker.AGENT, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void violationForFinancialGuarantee() {
        NormalizedEvent promise = event(EventType.FINANCIAL_OUTCOME_GUARANTEED, 1, "guaranteed", Speaker.AGENT, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void violationForUnsupportedCommitment() {
        NormalizedEvent promise = event(EventType.UNSUPPORTED_COMMITMENT, 1, "don't worry", Speaker.AGENT, false, false);
        VerificationResult result = verifier.processEvent(promise, tracker, rules);

        assertThat(result).isNotNull();
        assertThat(result.outcome()).isEqualTo(VerificationResult.Outcome.VIOLATION);
    }
}