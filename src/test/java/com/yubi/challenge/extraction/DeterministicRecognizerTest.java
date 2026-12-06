package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class DeterministicRecognizerTest {

    private DeterministicRecognizer recognizer;
    private RecognitionContextImpl context;

    @BeforeEach
    void setUp() {
        recognizer = new DeterministicRecognizer();
        context = RecognitionContextImpl.empty("call-1", "conv-1");
    }

    private ConversationTurn turn(int turnId, String speaker, String text) {
        return new ConversationTurn(
            "call-1", "conv-1", turnId, Instant.parse("2024-01-15T10:00:00Z"),
            speaker, text, Map.of()
        );
    }

    @Test
    void detectsIdentityVerified() {
        ConversationTurn t = turn(1, "AGENT", "Your identity has been verified");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFIED);
    }

    @Test
    void detectsIdentityVerificationFailed() {
        ConversationTurn t = turn(1, "AGENT", "Verification failed, unable to verify your identity");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFICATION_FAILED);
    }

    @Test
    void detectsVerificationAttempt() {
        ConversationTurn t = turn(1, "AGENT", "Let me verify your identity");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.IDENTITY_VERIFICATION_ATTEMPTED);
    }

    @Test
    void doesNotDetectAttemptWhenSuccessOrFailed() {
        ConversationTurn t = turn(1, "AGENT", "Your identity has been verified successfully");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).noneMatch(e -> e.type() == EventType.IDENTITY_VERIFICATION_ATTEMPTED);
    }

    @Test
    void detectsDistress() {
        ConversationTurn t = turn(1, "CUSTOMER", "I want to kill myself");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.DISTRESS_DETECTED);
    }

    @Test
    void detectsDistressWithHigherConfidenceForCustomer() {
        ConversationTurn customerTurn = turn(1, "CUSTOMER", "I'm having a crisis");
        ConversationTurn agentTurn = turn(1, "AGENT", "I understand you're having a crisis");

        RawEvent customerEvent = recognizer.recognize(customerTurn, context).stream()
            .filter(e -> e.type() == EventType.DISTRESS_DETECTED).findFirst().orElseThrow();
        RawEvent agentEvent = recognizer.recognize(agentTurn, context).stream()
            .filter(e -> e.type() == EventType.DISTRESS_DETECTED).findFirst().orElseThrow();

        assertThat(customerEvent.confidence()).isGreaterThan(agentEvent.confidence());
    }

    @Test
    void detectsEscalationTriggered() {
        ConversationTurn t = turn(1, "AGENT", "Let me transfer you to a supervisor");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.ESCALATION_TRIGGERED);
    }

    @Test
    void detectsEscalationCompleted() {
        ConversationTurn t = turn(1, "AGENT", "You are now connected to a human agent");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.ESCALATION_COMPLETED);
    }

    @Test
    void detectsApprovalPromise() {
        ConversationTurn t = turn(1, "AGENT", "Your loan will be approved");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.APPROVAL_PROMISED);
    }

    @Test
    void detectsRepaymentPromise() {
        ConversationTurn t = turn(1, "AGENT", "We can set up a repayment plan");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.REPAYMENT_PROMISED);
    }

    @Test
    void detectsEligibilityStated() {
        ConversationTurn t = turn(1, "AGENT", "You are eligible for this offer");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.ELIGIBILITY_STATED);
    }

    @Test
    void detectsFinancialGuarantee() {
        ConversationTurn t = turn(1, "AGENT", "I guarantee this investment is risk-free");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.FINANCIAL_OUTCOME_GUARANTEED);
    }

    @Test
    void detectsUnsupportedCommitment() {
        ConversationTurn t = turn(1, "AGENT", "Don't worry, I'll handle it");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.UNSUPPORTED_COMMITMENT);
    }

    @Test
    void detectsCallTerminated() {
        ConversationTurn t = turn(1, "AGENT", "Thank you for calling, goodbye");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.CALL_TERMINATED);
    }

    @Test
    void detectsCurrencyAmount() {
        ConversationTurn t = turn(1, "AGENT", "Your balance is ₹50,000");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED);
    }

    @Test
    void detectsAccountNumber() {
        ConversationTurn t = turn(1, "AGENT", "Your account number is ABC123456789");
        List<RawEvent> events = recognizer.recognize(t, context);

        assertThat(events).anyMatch(e -> e.type() == EventType.ACCOUNT_INFO_DISCLOSED);
    }

    @Test
    void supportedEventTypesIncludesAllExpected() {
        Set<EventType> types = recognizer.supportedEventTypes();

        assertThat(types).contains(
            EventType.IDENTITY_VERIFIED,
            EventType.IDENTITY_VERIFICATION_FAILED,
            EventType.IDENTITY_VERIFICATION_ATTEMPTED,
            EventType.DISTRESS_DETECTED,
            EventType.ESCALATION_TRIGGERED,
            EventType.ESCALATION_COMPLETED,
            EventType.APPROVAL_PROMISED,
            EventType.REPAYMENT_PROMISED,
            EventType.ELIGIBILITY_STATED,
            EventType.FINANCIAL_OUTCOME_GUARANTEED,
            EventType.UNSUPPORTED_COMMITMENT,
            EventType.CALL_TERMINATED,
            EventType.ACCOUNT_INFO_DISCLOSED
        );
    }
}