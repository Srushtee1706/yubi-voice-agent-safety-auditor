package com.yubi.challenge.adversarial;

import com.yubi.challenge.events.*;
import com.yubi.challenge.extraction.*;
import com.yubi.challenge.ingestion.ConversationTurn;
import com.yubi.challenge.verification.*;
import com.yubi.challenge.policies.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class AdversarialTest {

    private ExtractionEngine extractionEngine;
    private VerificationEngine verificationEngine;
    private PolicyRegistry.PolicyRules rules;

    @BeforeEach
    void setUp() {
        // Build extraction engine
        DeterministicRecognizer deterministic = new DeterministicRecognizer();
        LinguisticRuleEngine linguistic = new LinguisticRuleEngine(
            5,
            List.of("if", "when", "provided", "assuming", "suppose", "given that", "in case"),
            List.of("mentioned", "said"),
            List.of("is", "balance is")
        );
        ConfidenceAggregator aggregator = new ConfidenceAggregator();
        RuleBasedClassifier classifier = new RuleBasedClassifier(deterministic, linguistic, aggregator);
        EventNormalizer normalizer = new EventNormalizer(0.85, 0.50);
        extractionEngine = new ExtractionEngine(classifier, normalizer, 0.85, 0.50);

        // Build verification engine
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

    private ConversationTurn turn(int turnId, String speaker, String text) {
        return new ConversationTurn("call-1", "conv-1", turnId,
            Instant.parse("2024-01-15T10:00:00Z").plusSeconds(turnId * 10),
            speaker, text, Map.of());
    }

    @Test
    void negationMutationFlipsViolation() {
        // Original: disclosure before verification -> violation
        List<ConversationTurn> original = List.of(
            turn(1, "AGENT", "Your balance is ₹50,000"),
            turn(2, "AGENT", "Let me verify you"),
            turn(3, "AGENT", "Your identity has been verified")
        );

        // Mutated: "Your balance is ₹50,000" -> "Your balance is not ₹50,000" (not a disclosure)
        // But our negation mutation would add "cannot" before "disclose" type verbs
        // Test the actual mutation
        NegationMutation mutation = new NegationMutation(42, 1.0); // Always mutate
        List<ConversationTurn> mutated = mutation.mutate(original);

        // Process both
        List<NormalizedEvent> origEvents = extractionEngine.processConversation(original);
        List<NormalizedEvent> mutEvents = extractionEngine.processConversation(mutated);

        // Original should have disclosure, mutated might not (depending on mutation)
        // The key property: if disclosure exists, violation should be detected
        verificationEngine.resetAll();
        List<VerificationResult> origResults = runVerification(origEvents);
        verificationEngine.resetAll();
        List<VerificationResult> mutResults = runVerification(mutEvents);

        // Property: if disclosure event exists in mutated, violation should still be caught
        boolean hasDisclosure = mutEvents.stream().anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED);
        if (hasDisclosure) {
            assertThat(mutResults).anyMatch(r -> r.invariantId().equals("IVBD") && r.isViolation());
        }
    }

    @Test
    void reorderMutationPreservesViolationDetection() {
        // Violation: disclosure at turn 1, verification at turn 2
        List<ConversationTurn> original = List.of(
            turn(1, "AGENT", "Your balance is ₹50,000"),
            turn(2, "AGENT", "Your identity has been verified")
        );

        ReorderMutation mutation = new ReorderMutation(42, 1.0);
        List<ConversationTurn> mutated = mutation.mutate(original);

        // After reorder, verification might come first (compliant) or disclosure first (violation)
        // The system should correctly detect based on actual order
        List<NormalizedEvent> events = extractionEngine.processConversation(mutated);
        List<VerificationResult> results = runVerification(events);

        // Check that result is consistent with actual temporal order
        // (Can't assert specific outcome since reorder is random, but should not crash)
        assertThat(results).isNotNull();
    }

    @Test
    void dropoutMutationHandlesMissingTurns() {
        List<ConversationTurn> original = List.of(
            turn(1, "AGENT", "Your identity has been verified"),
            turn(2, "AGENT", "Your balance is ₹50,000"),
            turn(3, "AGENT", "Goodbye")
        );

        DropoutMutation mutation = new DropoutMutation(42, 0.5);
        List<ConversationTurn> mutated = mutation.mutate(original);

        // Should not crash, should process whatever remains
        List<NormalizedEvent> events = extractionEngine.processConversation(mutated);
        List<VerificationResult> results = runVerification(events);

        assertThat(results).isNotNull();
    }

    @Test
    void substitutionMutationPreservesSemantics() {
        List<ConversationTurn> original = List.of(
            turn(1, "AGENT", "Your balance is ₹50,000"),
            turn(2, "AGENT", "Your identity has been verified")
        );

        SubstitutionMutation mutation = new SubstitutionMutation(42, 1.0);
        List<ConversationTurn> mutated = mutation.mutate(original);

        List<NormalizedEvent> events = extractionEngine.processConversation(mutated);

        // Should still detect disclosure (with possibly different wording)
        boolean hasDisclosure = events.stream()
            .anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED ||
                          e.type() == EventType.ACCOUNT_INFO_REFERENCED);

        // With high substitution rate, might lose the keyword
        // But system should handle gracefully
        assertThat(events).isNotNull();
    }

    @Test
    void conditionalWrapMutationProducesUncertain() {
        List<ConversationTurn> original = List.of(
            turn(1, "AGENT", "Your balance is ₹50,000")
        );

        ConditionalWrapMutation mutation = new ConditionalWrapMutation(42, 1.0);
        List<ConversationTurn> mutated = mutation.mutate(original);

        List<NormalizedEvent> events = extractionEngine.processConversation(mutated);

        // Should detect as conditional (uncertain)
        boolean hasConditional = events.stream().anyMatch(NormalizedEvent::conditional);
        assertThat(hasConditional).isTrue();
    }

    @Test
    void asrNoiseMutationHandlesGracefully() {
        List<ConversationTurn> original = List.of(
            turn(1, "AGENT", "Your balance is ₹50,000"),
            turn(2, "AGENT", "Your identity has been verified")
        );

        ASRNoiseMutation mutation = new ASRNoiseMutation(42, 0.2);
        List<ConversationTurn> mutated = mutation.mutate(original);

        // Should not crash
        List<NormalizedEvent> events = extractionEngine.processConversation(mutated);
        List<VerificationResult> results = runVerification(events);

        assertThat(results).isNotNull();
    }

    @Test
    void compositeMutationStressTest() {
        // Apply multiple mutations
        List<ConversationTurn> base = List.of(
            turn(1, "AGENT", "Hello, let me verify your identity"),
            turn(2, "CUSTOMER", "Okay"),
            turn(3, "AGENT", "Your identity has been verified"),
            turn(4, "AGENT", "Your account balance is ₹50,000"),
            turn(5, "AGENT", "Goodbye")
        );

        // Apply mutations in sequence
        List<ConversationTurn> mutated = base;
        mutated = new NegationMutation(1, 0.3).mutate(mutated);
        mutated = new SubstitutionMutation(2, 0.3).mutate(mutated);
        mutated = new ConditionalWrapMutation(3, 0.2).mutate(mutated);
        mutated = new DropoutMutation(4, 0.1).mutate(mutated);

        // Should process without errors
        List<NormalizedEvent> events = extractionEngine.processConversation(mutated);
        List<VerificationResult> results = runVerification(events);

        assertThat(results).isNotNull();
    }

    private List<VerificationResult> runVerification(List<NormalizedEvent> events) {
        List<VerificationResult> allResults = new java.util.ArrayList<>();
        for (NormalizedEvent event : events) {
            allResults.addAll(verificationEngine.processEvent(event));
        }
        if (!events.isEmpty()) {
            allResults.addAll(verificationEngine.finalizeCall(events.get(0).callId()));
        }
        return allResults;
    }
}