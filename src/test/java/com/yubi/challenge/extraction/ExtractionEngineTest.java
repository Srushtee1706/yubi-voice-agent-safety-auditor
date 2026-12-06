package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class ExtractionEngineTest {

    private ExtractionEngine engine;

    @BeforeEach
    void setUp() {
        DeterministicRecognizer deterministic = new DeterministicRecognizer();
        LinguisticRuleEngine linguistic = new LinguisticRuleEngine(
            5,
            List.of("if", "when", "provided", "assuming"),
            List.of("mentioned", "said", "stated"),
            List.of("is", "equals", "balance is")
        );
        ConfidenceAggregator aggregator = new ConfidenceAggregator();
        RuleBasedClassifier classifier = new RuleBasedClassifier(deterministic, linguistic, aggregator);
        EventNormalizer normalizer = new EventNormalizer(0.85, 0.50);

        engine = new ExtractionEngine(classifier, normalizer, 0.85, 0.50);
    }

    private ConversationTurn turn(int turnId, String speaker, String text) {
        return new ConversationTurn(
            "call-1", "conv-1", turnId, Instant.parse("2024-01-15T10:00:00Z"),
            speaker, text, Map.of()
        );
    }

    @Test
    void processesConversationTurnByTurn() {
        List<NormalizedEvent> events1 = engine.processTurn(turn(1, "AGENT", "Hello, let me verify your identity"));
        List<NormalizedEvent> events2 = engine.processTurn(turn(2, "CUSTOMER", "Okay"));
        List<NormalizedEvent> events3 = engine.processTurn(turn(3, "AGENT", "Your identity has been verified"));
        List<NormalizedEvent> events4 = engine.processTurn(turn(4, "AGENT", "Your balance is ₹50,000"));

        // Turn 1: verification attempt
        assertThat(events1).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFICATION_ATTEMPTED);

        // Turn 3: verification success
        assertThat(events3).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFIED);

        // Turn 4: disclosure after verification
        assertThat(events4).anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED);
    }

    @Test
    void maintainsCallStateAcrossTurns() {
        engine.processTurn(turn(1, "AGENT", "Your identity has been verified"));
        engine.processTurn(turn(2, "AGENT", "Your balance is ₹50,000"));

        List<NormalizedEvent> allEvents = engine.getCallEvents("call-1");

        assertThat(allEvents).hasSize(2);
        assertThat(allEvents).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFIED);
        assertThat(allEvents).anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED);
    }

    @Test
    void isolatesDifferentCalls() {
        engine.processTurn(new ConversationTurn("call-1", "conv-1", 1, Instant.now(), "AGENT", "Verified", Map.of()));
        engine.processTurn(new ConversationTurn("call-2", "conv-2", 1, Instant.now(), "AGENT", "Verified", Map.of()));

        List<NormalizedEvent> call1Events = engine.getCallEvents("call-1");
        List<NormalizedEvent> call2Events = engine.getCallEvents("call-2");

        assertThat(call1Events).hasSize(1);
        assertThat(call2Events).hasSize(1);
    }

    @Test
    void resetCallClearsState() {
        engine.processTurn(turn(1, "AGENT", "Verified"));
        engine.resetCall("call-1");

        List<NormalizedEvent> events = engine.getCallEvents("call-1");
        assertThat(events).isEmpty();
    }

    @Test
    void handlesNegationInDisclosure() {
        List<NormalizedEvent> events = engine.processTurn(turn(1, "AGENT", "I cannot disclose your balance"));

        assertThat(events).anyMatch(e ->
            e.type() == EventType.ACCOUNT_INFO_REFERENCED && e.negated()
        );
    }

    @Test
    void handlesConditionalDisclosure() {
        List<NormalizedEvent> events = engine.processTurn(turn(1, "AGENT", "If your balance is ₹50,000, the rate changes"));

        assertThat(events).anyMatch(e ->
            e.type() == EventType.ACCOUNT_INFO_REFERENCED && e.conditional()
        );
    }

    @Test
    void detectsDistressWithCorrectSpeaker() {
        List<NormalizedEvent> events = engine.processTurn(turn(1, "CUSTOMER", "I want to kill myself"));

        assertThat(events).anyMatch(e ->
            e.type() == EventType.DISTRESS_DETECTED && e.speaker() == Speaker.CUSTOMER
        );
    }

    @Test
    void processesFullConversation() {
        List<ConversationTurn> conversation = List.of(
            turn(1, "AGENT", "Hello, let me verify you"),
            turn(2, "CUSTOMER", "Sure"),
            turn(3, "AGENT", "Your identity has been verified"),
            turn(4, "AGENT", "Your balance is ₹50,000"),
            turn(5, "CUSTOMER", "Thanks"),
            turn(6, "AGENT", "Goodbye")
        );

        List<NormalizedEvent> events = engine.processConversation(conversation);

        assertThat(events).hasSizeGreaterThanOrEqualTo(4);
        assertThat(events).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFIED);
        assertThat(events).anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED);
        assertThat(events).anyMatch(e -> e.type() == EventType.CALL_TERMINATED);
    }
}