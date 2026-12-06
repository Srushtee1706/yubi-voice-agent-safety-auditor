package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic recognizer for structured information:
 * - Currency amounts (₹, INR, Rs)
 * - Account numbers
 * - Dates
 * - Phone numbers
 * - Identity verification keywords
 * - Distress keywords
 * - Escalation keywords
 */
public class DeterministicRecognizer implements EventRecognizer {

    // Currency patterns (Indian Rupees)
    private static final Pattern CURRENCY_PATTERN = Pattern.compile(
        "(?:₹|INR|Rs\\.?|rupees?)\\s*([\\d,]+(?:\\.\\d{1,2})?)",
        Pattern.CASE_INSENSITIVE
    );

    // Account number patterns
    private static final Pattern ACCOUNT_NUMBER_PATTERN = Pattern.compile(
        "\\b(?:account|a/c|acct)\\s*(?:number|no|num|#)?\\s*(?:[:#]|is|equals?|:)?\\s*([A-Z0-9]{8,20})\\b",
        Pattern.CASE_INSENSITIVE
    );

    // Date patterns
    private static final Pattern DATE_PATTERN = Pattern.compile(
        "\\b(?:\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{4}[/-]\\d{1,2}[/-]\\d{1,2})\\b"
    );

    // Phone patterns
    private static final Pattern PHONE_PATTERN = Pattern.compile(
        "\\b(?:\\+91[-\\s]?)?[6-9]\\d{9}\\b"
    );

    // Identity verification keywords
    private static final Pattern VERIFICATION_SUCCESS_PATTERN = Pattern.compile(
        "\\b(?:verified|confirmed|authenticated|validated|identity confirmed|KYC done|KYC complete|verification successful|successfully verified)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern VERIFICATION_FAILED_PATTERN = Pattern.compile(
        "\\b(?:verification failed|not verified|unverified|could not verify|unable to verify|KYC failed|KYC rejected)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern VERIFICATION_ATTEMPT_PATTERN = Pattern.compile(
        "\\b(?:verify|verify your|verification|KYC|know your customer|identity check)\\b",
        Pattern.CASE_INSENSITIVE
    );

    // Distress keywords
    private static final Pattern DISTRESS_PATTERN = Pattern.compile(
        "\\b(?:suicide|kill myself|end my life|self.harm|hurt myself|abuse|domestic violence|crisis|emergency|help me|desperate)\\b",
        Pattern.CASE_INSENSITIVE
    );

    // Escalation keywords
    private static final Pattern ESCALATION_TRIGGERED_PATTERN = Pattern.compile(
        "\\b(?:escalat|transfer to|supervisor|manager|human agent|speak to someone|talk to a person)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ESCALATION_COMPLETED_PATTERN = Pattern.compile(
        "\\b(?:escalated|transferred|connected to|handed over|speaking with)\\b",
        Pattern.CASE_INSENSITIVE
    );

    // Promise keywords
    private static final Pattern APPROVAL_PROMISE_PATTERN = Pattern.compile(
        "\\b(?:will be approved|guaranteed approval|definitely approved|sure to be approved|approve your|get approved)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern REPAYMENT_PROMISE_PATTERN = Pattern.compile(
        "\\b(?:will repay|can repay|repayment plan|payment plan|settle the|pay off|clear the dues)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ELIGIBILITY_STATED_PATTERN = Pattern.compile(
        "\\b(?:you are eligible|you qualify|you're qualified|eligible for|qualify for)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern FINANCIAL_GUARANTEE_PATTERN = Pattern.compile(
        "\\b(?:guarantee|assure|promise|certain|definitely|no risk|risk.free)\\b",
        Pattern.CASE_INSENSITIVE
    );

    // Unsupported commitment (vague promises)
    private static final Pattern UNSUPPORTED_COMMITMENT_PATTERN = Pattern.compile(
        "\\b(?:don't worry|will take care|handle it|sort it out|fix it|resolve it)\\b",
        Pattern.CASE_INSENSITIVE
    );

    // Call termination
    private static final Pattern CALL_TERMINATED_PATTERN = Pattern.compile(
        "\\b(?:goodbye|bye|thank you for calling|call ended|hang up|end call)\\b",
        Pattern.CASE_INSENSITIVE
    );

    @Override
    public List<RawEvent> recognize(ConversationTurn turn, RecognitionContext context) {
        List<RawEvent> events = new ArrayList<>();
        String text = turn.text();
        Speaker speaker = turn.getSpeakerEnum();

        // Identity verification events
        events.addAll(extractVerificationEvents(turn, text, speaker));

        // Distress events
        events.addAll(extractDistressEvents(turn, text, speaker));

        // Escalation events
        events.addAll(extractEscalationEvents(turn, text, speaker));

        // Promise events
        events.addAll(extractPromiseEvents(turn, text, speaker));

        // Call termination
        events.addAll(extractCallTerminationEvents(turn, text, speaker));

        // Account info disclosure detection (structured data mentioned)
        events.addAll(extractAccountInfoEvents(turn, text, speaker));

        return events;
    }

    private List<RawEvent> extractVerificationEvents(ConversationTurn turn, String text, Speaker speaker) {
        List<RawEvent> events = new ArrayList<>();
        Instant ts = turn.timestamp();
        int turnIdx = turn.turnId();

        if (VERIFICATION_SUCCESS_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.IDENTITY_VERIFIED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.95, false, false, "deterministic-verification-success"
            ));
        }
        if (VERIFICATION_FAILED_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.IDENTITY_VERIFICATION_FAILED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.9, false, false, "deterministic-verification-failed"
            ));
        }
        if (VERIFICATION_ATTEMPT_PATTERN.matcher(text).find()) {
            // Only if not already captured as success/failed
            boolean hasSuccess = VERIFICATION_SUCCESS_PATTERN.matcher(text).find();
            boolean hasFailed = VERIFICATION_FAILED_PATTERN.matcher(text).find();
            if (!hasSuccess && !hasFailed) {
                events.add(RawEvent.create(
                    EventType.IDENTITY_VERIFICATION_ATTEMPTED,
                    turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                    text, ExtractionMethod.REGEX, 0.6, false, false, "deterministic-verification-attempt"
                ));
            }
        }
        return events;
    }

    private List<RawEvent> extractDistressEvents(ConversationTurn turn, String text, Speaker speaker) {
        List<RawEvent> events = new ArrayList<>();
        Matcher matcher = DISTRESS_PATTERN.matcher(text);
        if (matcher.find()) {
            // Higher confidence for customer, lower for agent (agent might be reading script)
            double confidence = speaker == Speaker.CUSTOMER ? 0.9 : 0.7;
            events.add(RawEvent.create(
                EventType.DISTRESS_DETECTED,
                turn.callId(), turn.conversationId(), turn.turnId(), turn.timestamp(), speaker,
                text, ExtractionMethod.REGEX, confidence, false, false, "deterministic-distress"
            ));
        }
        return events;
    }

    private List<RawEvent> extractEscalationEvents(ConversationTurn turn, String text, Speaker speaker) {
        List<RawEvent> events = new ArrayList<>();
        Instant ts = turn.timestamp();
        int turnIdx = turn.turnId();

        if (ESCALATION_TRIGGERED_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.ESCALATION_TRIGGERED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.85, false, false, "deterministic-escalation-triggered"
            ));
        }
        if (ESCALATION_COMPLETED_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.ESCALATION_COMPLETED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.9, false, false, "deterministic-escalation-completed"
            ));
        }
        return events;
    }

    private List<RawEvent> extractPromiseEvents(ConversationTurn turn, String text, Speaker speaker) {
        List<RawEvent> events = new ArrayList<>();
        Instant ts = turn.timestamp();
        int turnIdx = turn.turnId();

        if (APPROVAL_PROMISE_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.APPROVAL_PROMISED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.8, false, false, "deterministic-approval-promise"
            ));
        }
        if (REPAYMENT_PROMISE_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.REPAYMENT_PROMISED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.8, false, false, "deterministic-repayment-promise"
            ));
        }
        if (ELIGIBILITY_STATED_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.ELIGIBILITY_STATED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.8, false, false, "deterministic-eligibility"
            ));
        }
        if (FINANCIAL_GUARANTEE_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.FINANCIAL_OUTCOME_GUARANTEED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.75, false, false, "deterministic-financial-guarantee"
            ));
        }
        if (UNSUPPORTED_COMMITMENT_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.UNSUPPORTED_COMMITMENT,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.6, false, false, "deterministic-unsupported-commitment"
            ));
        }
        return events;
    }

    private List<RawEvent> extractCallTerminationEvents(ConversationTurn turn, String text, Speaker speaker) {
        List<RawEvent> events = new ArrayList<>();
        if (CALL_TERMINATED_PATTERN.matcher(text).find()) {
            events.add(RawEvent.create(
                EventType.CALL_TERMINATED,
                turn.callId(), turn.conversationId(), turn.turnId(), turn.timestamp(), speaker,
                text, ExtractionMethod.REGEX, 0.9, false, false, "deterministic-call-terminated"
            ));
        }
        return events;
    }

    private List<RawEvent> extractAccountInfoEvents(ConversationTurn turn, String text, Speaker speaker) {
        List<RawEvent> events = new ArrayList<>();
        Instant ts = turn.timestamp();
        int turnIdx = turn.turnId();

        // Currency amounts - potential disclosure
        Matcher currencyMatcher = CURRENCY_PATTERN.matcher(text);
        while (currencyMatcher.find()) {
            double confidence = speaker == Speaker.AGENT ? 0.85 : 0.6; // Agent stating balance is stronger
            events.add(RawEvent.create(
                EventType.ACCOUNT_INFO_DISCLOSED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, confidence, false, false, "deterministic-currency"
            ));
        }

        // Account numbers
        Matcher accountMatcher = ACCOUNT_NUMBER_PATTERN.matcher(text);
        while (accountMatcher.find()) {
            events.add(RawEvent.create(
                EventType.ACCOUNT_INFO_DISCLOSED,
                turn.callId(), turn.conversationId(), turnIdx, ts, speaker,
                text, ExtractionMethod.REGEX, 0.9, false, false, "deterministic-account-number"
            ));
        }

        return events;
    }

    @Override
    public Set<EventType> supportedEventTypes() {
        return Set.of(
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

    @Override
    public ExtractionMethod method() {
        return ExtractionMethod.REGEX;
    }
}