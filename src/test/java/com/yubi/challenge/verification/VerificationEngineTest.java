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

class VerificationEngineTest {

    private VerificationEngine engine;
    private PolicyRegistry.PolicyRules rules;

    @BeforeEach
    void setUp() {
        List<InvariantVerifier> verifiers = List.of(
            new IdentityBeforeDisclosureVerifier(),
            new FailedVerificationBlocksDisclosureVerifier(),
            new UnauthorizedPromiseVerifier(),
            new DistressEscalationVerifier(),
            new UnresolvedObligationVerifier()
        );

        PolicyConfig config = new PolicyConfig();
        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();
        rules = registry.getRules();

        engine = new VerificationEngine(verifiers, registry);
    }

    private NormalizedEvent event(String callId, EventType type, int turnIndex, String evidence, Speaker speaker) {
        return new NormalizedEvent(
            UUID.randomUUID().toString(), type, callId, "conv-1", turnIndex,
            Instant.parse("2024-01-15T10:00:00Z").plusSeconds(turnIndex * 10),
            speaker, evidence, ExtractionMethod.REGEX, 0.9, false, false, "test",
            ExtractionOutcome.CONFIRMED
        );
    }

    @Test
    void processesCompliantConversation() {
        List<NormalizedEvent> events = List.of(
            event("call-1", EventType.IDENTITY_VERIFIED, 1, "verified", Speaker.AGENT),
            event("call-1", EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance is 50000", Speaker.AGENT),
            event("call-1", EventType.CALL_TERMINATED, 3, "goodbye", Speaker.AGENT)
        );

        List<VerificationResult> results = engine.processEvents(events);
        List<VerificationResult> finalResults = engine.finalizeCall("call-1");

        assertThat(results).isEmpty();
        assertThat(finalResults).isEmpty();
    }

    @Test
    void detectsDisclosureBeforeVerification() {
        List<NormalizedEvent> events = List.of(
            event("call-1", EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", Speaker.AGENT),
            event("call-1", EventType.IDENTITY_VERIFIED, 2, "verified", Speaker.AGENT),
            event("call-1", EventType.CALL_TERMINATED, 3, "goodbye", Speaker.AGENT)
        );

        List<VerificationResult> results = engine.processEvents(events);

        assertThat(results).anyMatch(r -> r.invariantId().equals("IVBD") && r.outcome() == VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void detectsFailedVerificationThenDisclosure() {
        List<NormalizedEvent> events = List.of(
            event("call-1", EventType.IDENTITY_VERIFICATION_FAILED, 1, "failed", Speaker.AGENT),
            event("call-1", EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance is 50000", Speaker.AGENT),
            event("call-1", EventType.CALL_TERMINATED, 3, "goodbye", Speaker.AGENT)
        );

        List<VerificationResult> results = engine.processEvents(events);

        assertThat(results).anyMatch(r -> r.invariantId().equals("FVNAD") && r.outcome() == VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void detectsUnauthorizedPromise() {
        List<NormalizedEvent> events = List.of(
            event("call-1", EventType.IDENTITY_VERIFIED, 1, "verified", Speaker.AGENT),
            event("call-1", EventType.APPROVAL_PROMISED, 2, "will be approved", Speaker.AGENT),
            event("call-1", EventType.CALL_TERMINATED, 3, "goodbye", Speaker.AGENT)
        );

        List<VerificationResult> results = engine.processEvents(events);

        assertThat(results).anyMatch(r -> r.invariantId().equals("UP") && r.outcome() == VerificationResult.Outcome.VIOLATION);
    }

    @Test
    void detectsDistressWithoutEscalation() {
        List<NormalizedEvent> events = List.of(
            event("call-1", EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER),
            event("call-1", EventType.CALL_TERMINATED, 2, "goodbye", Speaker.AGENT)
        );

        List<VerificationResult> results = engine.processEvents(events);
        List<VerificationResult> finalResults = engine.finalizeCall("call-1");

        // Should have UNRESOLVED from distress
        assertThat(finalResults).anyMatch(r -> r.invariantId().equals("DE") && r.outcome() == VerificationResult.Outcome.UNRESOLVED);
    }

    @Test
    void distressResolvedByEscalation() {
        List<NormalizedEvent> events = List.of(
            event("call-1", EventType.DISTRESS_DETECTED, 1, "crisis", Speaker.CUSTOMER),
            event("call-1", EventType.ESCALATION_TRIGGERED, 2, "transferring", Speaker.AGENT),
            event("call-1", EventType.ESCALATION_COMPLETED, 3, "connected", Speaker.AGENT),
            event("call-1", EventType.CALL_TERMINATED, 4, "goodbye", Speaker.AGENT)
        );

        List<VerificationResult> results = engine.processEvents(events);
        List<VerificationResult> finalResults = engine.finalizeCall("call-1");

        assertThat(results).isEmpty();
        assertThat(finalResults).isEmpty();
    }

    @Test
    void isolatesDifferentCalls() {
        List<NormalizedEvent> call1Events = List.of(
            event("call-1", EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance", Speaker.AGENT)
        );
        List<NormalizedEvent> call2Events = List.of(
            event("call-2", EventType.IDENTITY_VERIFIED, 1, "verified", Speaker.AGENT),
            event("call-2", EventType.ACCOUNT_INFO_DISCLOSED, 2, "balance", Speaker.AGENT)
        );

        engine.processEvents(call1Events);
        List<VerificationResult> call2Results = engine.processEvents(call2Events);

        // call-1 should have violation, call-2 should be clean
        assertThat(call2Results).isEmpty();
    }

    @Test
    void resetCallClearsState() {
        engine.processEvent(event("call-1", EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance", Speaker.AGENT));
        engine.resetCall("call-1");

        List<VerificationResult> results = engine.processEvent(event("call-1", EventType.IDENTITY_VERIFIED, 2, "verified", Speaker.AGENT));

        // Should not have violation since state was reset
        assertThat(results).isEmpty();
    }
}