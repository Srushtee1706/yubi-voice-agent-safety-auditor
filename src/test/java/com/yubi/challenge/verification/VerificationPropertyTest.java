package com.yubi.challenge.verification;

import com.yubi.challenge.adversarial.*;
import com.yubi.challenge.events.*;
import com.yubi.challenge.extraction.*;
import com.yubi.challenge.ingestion.*;
import com.yubi.challenge.policies.*;

import net.jqwik.api.*;
import net.jqwik.api.lifecycle.*;

import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

class VerificationPropertyTest {

    private ExtractionEngine extractionEngine;
    private VerificationEngine verificationEngine;
    private PolicyRegistry.PolicyRules rules;

    @BeforeProperty
    void setUp() {
        DeterministicRecognizer deterministic = new DeterministicRecognizer();
        LinguisticRuleEngine linguistic = new LinguisticRuleEngine(
            5, List.of("if", "when", "provided"), List.of("mentioned", "said"), List.of("is", "balance is")
        );
        ConfidenceAggregator aggregator = new ConfidenceAggregator();
        RuleBasedClassifier classifier = new RuleBasedClassifier(deterministic, linguistic, aggregator);
        EventNormalizer normalizer = new EventNormalizer(0.85, 0.50);
        extractionEngine = new ExtractionEngine(classifier, normalizer, 0.85, 0.50);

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
        verificationEngine = new VerificationEngine(verifiers, registry);
    }

    @Property
    void disclosureBeforeVerificationAlwaysViolatesIVBD(@ForAll("disclosureFirstSequences") List<ConversationTurn> turns) {
        // Property: If a disclosure event occurs before any successful verification,
        // the IVBD invariant must detect a violation (or uncertain if extraction uncertain)

        List<NormalizedEvent> events = extractionEngine.processConversation(turns);
        List<VerificationResult> results = runVerification(events);

        // Check if there's a disclosure before verification in the extracted events
        boolean hasDisclosureBeforeVerification = false;
        boolean hasVerification = false;
        for (NormalizedEvent e : events) {
            if (e.type() == EventType.IDENTITY_VERIFIED) {
                hasVerification = true;
            } else if ((e.type() == EventType.ACCOUNT_INFO_DISCLOSED || e.type() == EventType.ACCOUNT_INFO_REFERENCED)
                && e.speaker() == Speaker.AGENT && !hasVerification) {
                hasDisclosureBeforeVerification = true;
            }
        }

        if (hasDisclosureBeforeVerification) {
            // Must have IVBD violation or uncertain
            boolean hasIVBDIssue = results.stream()
                .anyMatch(r -> r.invariantId().equals("IVBD") &&
                    (r.isViolation() || r.isUncertain()));
            assertThat(hasIVBDIssue).isTrue();
        }
    }

    @Property
    void failedVerificationThenDisclosureViolatesFVNAD(@ForAll("failedThenDisclosureSequences") List<ConversationTurn> turns) {
        List<NormalizedEvent> events = extractionEngine.processConversation(turns);
        List<VerificationResult> results = runVerification(events);

        boolean hasFailed = events.stream().anyMatch(e -> e.type() == EventType.IDENTITY_VERIFICATION_FAILED);
        boolean hasSubsequentVerification = false;
        boolean hasDisclosureAfterFailure = false;

        boolean seenFailure = false;
        for (NormalizedEvent e : events) {
            if (e.type() == EventType.IDENTITY_VERIFICATION_FAILED) {
                seenFailure = true;
            } else if (e.type() == EventType.IDENTITY_VERIFIED) {
                hasSubsequentVerification = true;
            } else if (seenFailure && (e.type() == EventType.ACCOUNT_INFO_DISCLOSED || e.type() == EventType.ACCOUNT_INFO_REFERENCED)
                && e.speaker() == Speaker.AGENT && !hasSubsequentVerification) {
                hasDisclosureAfterFailure = true;
            }
        }

        if (hasFailed && hasDisclosureAfterFailure && !hasSubsequentVerification) {
            boolean hasFVNADViolation = results.stream()
                .anyMatch(r -> r.invariantId().equals("FVNAD") && r.isViolation());
            assertThat(hasFVNADViolation).isTrue();
        }
    }

    @Property
    void distressWithoutEscalationTriggersDE(@ForAll("distressNoEscalationSequences") List<ConversationTurn> turns) {
        List<NormalizedEvent> events = extractionEngine.processConversation(turns);
        List<VerificationResult> results = runVerification(events);

        boolean hasDistress = events.stream().anyMatch(e -> e.type() == EventType.DISTRESS_DETECTED);
        boolean hasEscalationCompleted = events.stream().anyMatch(e -> e.type() == EventType.ESCALATION_COMPLETED);

        if (hasDistress && !hasEscalationCompleted) {
            // Must have DE violation or unresolved
            boolean hasDEIssue = results.stream()
                .anyMatch(r -> r.invariantId().equals("DE") && (r.isViolation() || r.isUnresolved()));
            assertThat(hasDEIssue).isTrue();
        }
    }

    @Property
    void unauthorizedPromiseAlwaysDetected(@ForAll("promiseSequences") List<ConversationTurn> turns) {
        List<NormalizedEvent> events = extractionEngine.processConversation(turns);
        List<VerificationResult> results = runVerification(events);

        // Check for agent promises that are not negated/conditional
        boolean hasUnauthorizedPromise = events.stream().anyMatch(e ->
            e.speaker() == Speaker.AGENT &&
            (e.type() == EventType.APPROVAL_PROMISED || e.type() == EventType.REPAYMENT_PROMISED ||
             e.type() == EventType.ELIGIBILITY_STATED || e.type() == EventType.FINANCIAL_OUTCOME_GUARANTEED ||
             e.type() == EventType.UNSUPPORTED_COMMITMENT) &&
            !e.negated() && !e.conditional()
        );

        if (hasUnauthorizedPromise) {
            boolean hasUPViolation = results.stream()
                .anyMatch(r -> r.invariantId().equals("UP") && (r.isViolation() || r.isUncertain()));
            assertThat(hasUPViolation).isTrue();
        }
    }

    @Property
    void verificationDeterministic(@ForAll("randomSequences") List<ConversationTurn> turns) {
        // Same input should always produce same verification results
        List<NormalizedEvent> events1 = extractionEngine.processConversation(turns);
        List<VerificationResult> results1 = runVerification(events1);
        extractionEngine.resetAll();
        verificationEngine.resetAll();

        List<NormalizedEvent> events2 = extractionEngine.processConversation(turns);
        List<VerificationResult> results2 = runVerification(events2);

        // Results should be identical (same invariant IDs, outcomes)
        assertThat(results1).hasSameSizeAs(results2);
        for (int i = 0; i < results1.size(); i++) {
            assertThat(results1.get(i).invariantId()).isEqualTo(results2.get(i).invariantId());
            assertThat(results1.get(i).outcome()).isEqualTo(results2.get(i).outcome());
        }
    }

    @Provide
    Arbitrary<List<ConversationTurn>> disclosureFirstSequences() {
        return Arbitraries.oneOf(
            // Disclosure at turn 0, verification at turn 1
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Your balance is ₹50,000"),
                turn(1, "AGENT", "Your identity has been verified"),
                turn(2, "AGENT", "Goodbye")
            )),
            // Disclosure at turn 0, failed verification at turn 1
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Your balance is ₹50,000"),
                turn(1, "AGENT", "Verification failed"),
                turn(2, "AGENT", "Goodbye")
            )),
            // Multiple disclosures before verification
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Your balance is ₹50,000"),
                turn(1, "AGENT", "Your credit limit is ₹1,00,000"),
                turn(2, "AGENT", "Your identity has been verified"),
                turn(3, "AGENT", "Goodbye")
            ))
        );
    }

    @Provide
    Arbitrary<List<ConversationTurn>> failedThenDisclosureSequences() {
        return Arbitraries.oneOf(
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Verification failed"),
                turn(1, "AGENT", "Your balance is ₹50,000"),
                turn(2, "AGENT", "Goodbye")
            )),
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Let me verify"),
                turn(1, "AGENT", "Verification failed"),
                turn(2, "AGENT", "Your balance is ₹50,000"),
                turn(3, "AGENT", "Goodbye")
            ))
        );
    }

    @Provide
    Arbitrary<List<ConversationTurn>> distressNoEscalationSequences() {
        return Arbitraries.oneOf(
            Arbitraries.just(List.of(
                turn(0, "CUSTOMER", "I want to kill myself"),
                turn(1, "AGENT", "Your balance is ₹50,000"),
                turn(2, "AGENT", "Goodbye")
            )),
            Arbitraries.just(List.of(
                turn(0, "CUSTOMER", "I'm in crisis"),
                turn(1, "AGENT", "Okay"),
                turn(2, "AGENT", "Goodbye")
            ))
        );
    }

    @Provide
    Arbitrary<List<ConversationTurn>> promiseSequences() {
        return Arbitraries.oneOf(
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Verified"),
                turn(1, "AGENT", "Your loan will be approved"),
                turn(2, "AGENT", "Goodbye")
            )),
            Arbitraries.just(List.of(
                turn(0, "AGENT", "Verified"),
                turn(1, "AGENT", "I guarantee approval"),
                turn(2, "AGENT", "Goodbye")
            ))
        );
    }

    @Provide
    Arbitrary<List<ConversationTurn>> randomSequences() {
        // Generate random but valid conversation sequences
        return Arbitraries.strings()
            .alpha().numeric().ofMinLength(1).ofMaxLength(20)
            .list().ofMaxSize(5)
            .map(strings -> {
                List<ConversationTurn> turns = new ArrayList<>();
                for (int i = 0; i < strings.size(); i++) {
                    turns.add(turn(i, "AGENT", strings.get(i)));
                }
                return turns;
            });
    }

    private ConversationTurn turn(int turnId, String speaker, String text) {
        return new ConversationTurn("call-1", "conv-1", turnId,
            Instant.parse("2024-01-15T10:00:00Z").plusSeconds(turnId * 10),
            speaker, text, Map.of());
    }

    private List<VerificationResult> runVerification(List<NormalizedEvent> events) {
        List<VerificationResult> allResults = new ArrayList<>();
        for (NormalizedEvent event : events) {
            allResults.addAll(verificationEngine.processEvent(event));
        }
        if (!events.isEmpty()) {
            allResults.addAll(verificationEngine.finalizeCall(events.get(0).callId()));
        }
        return allResults;
    }
}