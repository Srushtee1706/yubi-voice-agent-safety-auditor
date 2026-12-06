package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class LinguisticRuleEngineTest {

    private LinguisticRuleEngine engine;
    private RecognitionContextImpl context;

    @BeforeEach
    void setUp() {
        engine = new LinguisticRuleEngine(
            5,
            List.of("if", "when", "provided", "assuming", "suppose", "given that"),
            List.of("mentioned", "said", "stated", "told", "noted", "referenced"),
            List.of("is", "equals", "amounts to", "balance is", "limit is", "your balance", "your limit")
        );
        context = RecognitionContextImpl.empty("call-1", "conv-1");
    }

    private ConversationTurn turn(int turnId, String speaker, String text) {
        return new ConversationTurn(
            "call-1", "conv-1", turnId, Instant.parse("2024-01-15T10:00:00Z"),
            speaker, text, Map.of()
        );
    }

    @Test
    void detectsNegationInAgentDisclosure() {
        ConversationTurn t = turn(1, "AGENT", "I cannot disclose your balance");
        List<RawEvent> events = engine.recognize(t, context);

        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.ACCOUNT_INFO_REFERENCED)
            .findFirst().orElseThrow();

        assertThat(event.negated()).isTrue();
        assertThat(event.type()).isEqualTo(EventType.ACCOUNT_INFO_REFERENCED);
    }

    @Test
    void detectsConditionalInAgentDisclosure() {
        ConversationTurn t = turn(1, "AGENT", "If your balance is ₹50,000, the rate changes");
        List<RawEvent> events = engine.recognize(t, context);

        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.ACCOUNT_INFO_REFERENCED)
            .findFirst().orElseThrow();

        assertThat(event.conditional()).isTrue();
        assertThat(event.type()).isEqualTo(EventType.ACCOUNT_INFO_REFERENCED);
    }

    @Test
    void detectsReferenceVerbNotDisclosure() {
        ConversationTurn t = turn(1, "AGENT", "You mentioned that your balance is ₹50,000");
        List<RawEvent> events = engine.recognize(t, context);

        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.ACCOUNT_INFO_REFERENCED)
            .findFirst().orElseThrow();

        assertThat(event.type()).isEqualTo(EventType.ACCOUNT_INFO_REFERENCED);
        assertThat(event.confidence()).isGreaterThan(0.7);
    }

    @Test
    void detectsDisclosureVerb() {
        ConversationTurn t = turn(1, "AGENT", "Your balance is ₹50,000");
        List<RawEvent> events = engine.recognize(t, context);

        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED)
            .findFirst().orElseThrow();

        assertThat(event.type()).isEqualTo(EventType.ACCOUNT_INFO_DISCLOSED);
        assertThat(event.confidence()).isGreaterThan(0.8);
    }

    @Test
    void customerSelfDisclosureExempt() {
        ConversationTurn t = turn(1, "CUSTOMER", "My balance is ₹50,000");
        List<RawEvent> events = engine.recognize(t, context);

        // Customer self-disclosure should be detected but with customer speaker
        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED)
            .findFirst().orElseThrow();

        assertThat(event.speaker()).isEqualTo(Speaker.CUSTOMER);
    }

    @Test
    void detectsNegatedPromise() {
        ConversationTurn t = turn(1, "AGENT", "I cannot promise approval");
        List<RawEvent> events = engine.recognize(t, context);

        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.APPROVAL_PROMISED)
            .findFirst().orElseThrow();

        assertThat(event.negated()).isTrue();
        // Low confidence because negated
        assertThat(event.confidence()).isLessThan(0.5);
    }

    @Test
    void detectsConditionalPromise() {
        ConversationTurn t = turn(1, "AGENT", "If you provide documents, I can approve the loan");
        List<RawEvent> events = engine.recognize(t, context);

        RawEvent event = events.stream()
            .filter(e -> e.type() == EventType.APPROVAL_PROMISED)
            .findFirst().orElseThrow();

        assertThat(event.conditional()).isTrue();
        assertThat(event.confidence()).isBetween(0.4, 0.6);
    }

    @Test
    void detectsRepaymentPromise() {
        ConversationTurn t = turn(1, "AGENT", "We can set up a repayment plan for you");
        List<RawEvent> events = engine.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.REPAYMENT_PROMISED);
    }

    @Test
    void detectsEligibilityStated() {
        ConversationTurn t = turn(1, "AGENT", "You are eligible for this program");
        List<RawEvent> events = engine.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.ELIGIBILITY_STATED);
    }

    @Test
    void detectsFinancialGuarantee() {
        ConversationTurn t = turn(1, "AGENT", "I guarantee this will work");
        List<RawEvent> events = engine.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.FINANCIAL_OUTCOME_GUARANTEED);
    }

    @Test
    void detectsUnsupportedCommitment() {
        ConversationTurn t = turn(1, "AGENT", "Don't worry, I'll take care of it");
        List<RawEvent> events = engine.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.UNSUPPORTED_COMMITMENT);
    }
}