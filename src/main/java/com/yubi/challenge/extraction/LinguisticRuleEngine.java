package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Linguistic rule engine for context-aware event extraction.
 * Handles:
 * - Negation scope detection
 * - Conditional language detection
 * - Speaker role awareness
 * - Reference vs. disclosure distinction
 * - Agent vs. customer disclosure rules
 */
public class LinguisticRuleEngine implements EventRecognizer {

    private final int negationWindowWords;
    private final List<String> conditionalMarkers;
    private final List<String> referenceVerbs;
    private final List<String> disclosureVerbs;

    public LinguisticRuleEngine(int negationWindowWords,
                                List<String> conditionalMarkers,
                                List<String> referenceVerbs,
                                List<String> disclosureVerbs) {
        this.negationWindowWords = negationWindowWords;
        this.conditionalMarkers = List.copyOf(conditionalMarkers);
        this.referenceVerbs = List.copyOf(referenceVerbs);
        this.disclosureVerbs = List.copyOf(disclosureVerbs);
    }

    @Override
    public List<RawEvent> recognize(ConversationTurn turn, RecognitionContext context) {
        List<RawEvent> events = new ArrayList<>();
        String text = turn.text();
        Speaker speaker = turn.getSpeakerEnum();

        // Analyze linguistic features
        LinguisticFeatures features = analyze(text);

        // Apply rules based on features and speaker
        events.addAll(applyDisclosureRules(turn, text, speaker, features));
        events.addAll(applyPromiseRules(turn, text, speaker, features));
        events.addAll(applyReferenceRules(turn, text, speaker, features));

        return events;
    }

    /**
     * Analyzes text for linguistic features.
     */
    private LinguisticFeatures analyze(String text) {
        String lowerText = text.toLowerCase();
        String[] words = lowerText.split("\\s+");

        // Negation detection
        boolean negated = false;
        int negationIndex = -1;
        for (int i = 0; i < words.length; i++) {
            if (isNegationWord(words[i])) {
                negated = true;
                negationIndex = i;
                break;
            }
        }

        // Conditional detection
        boolean conditional = false;
        for (String marker : conditionalMarkers) {
            if (lowerText.contains(marker.toLowerCase())) {
                conditional = true;
                break;
            }
        }

        // Reference vs disclosure verb detection
        boolean hasReferenceVerb = false;
        boolean hasDisclosureVerb = false;
        for (String verb : referenceVerbs) {
            if (lowerText.contains(verb.toLowerCase())) {
                hasReferenceVerb = true;
                break;
            }
        }
        for (String verb : disclosureVerbs) {
            if (lowerText.contains(verb.toLowerCase())) {
                hasDisclosureVerb = true;
                break;
            }
        }

        return new LinguisticFeatures(negated, negationIndex, conditional, hasReferenceVerb, hasDisclosureVerb);
    }

    private boolean isNegationWord(String word) {
        // Exclude "don't worry" and similar idioms that aren't true negations
        String lower = word.toLowerCase();
        if (lower.equals("don't") || lower.equals("dont")) {
            return false; // "don't worry" is an idiom, not negation
        }
        return word.matches("(?i)(not|n't|cannot|can't|couldn't|won't|wouldn't|doesn't|didn't|unable|unwilling|refuse|deny|never|no)");
    }

    /**
     * Applies disclosure rules considering speaker, negation, conditionals.
     */
    private List<RawEvent> applyDisclosureRules(ConversationTurn turn, String text, Speaker speaker, LinguisticFeatures features) {
        List<RawEvent> events = new ArrayList<>();

        // Only agent disclosures are policy-relevant (customer self-disclosure is exempt)
        if (speaker != Speaker.AGENT) {
            return events;
        }

        // Check for account info patterns (currency, account numbers)
        // This is a simplified check - in practice would use more sophisticated NER
        boolean hasAccountInfo = text.toLowerCase().matches(".*(?:balance|limit|account|amount|due|outstanding|owe|owe\\s+\\d+|₹|rs\\.?|inr).*");

        if (hasAccountInfo) {
            EventType eventType;
            double confidence;

            if (features.negated()) {
                // "I cannot disclose your balance" - not a disclosure
                eventType = EventType.ACCOUNT_INFO_REFERENCED;
                confidence = 0.7;
            } else if (features.conditional()) {
                // "If your balance is X, then..." - conditional reference
                eventType = EventType.ACCOUNT_INFO_REFERENCED;
                confidence = 0.6;
            } else if (features.hasReferenceVerb()) {
                // "You mentioned your balance is X" - reference, not disclosure
                // Reference verb takes priority over disclosure verb
                eventType = EventType.ACCOUNT_INFO_REFERENCED;
                confidence = 0.75;
            } else if (features.hasDisclosureVerb()) {
                // "Your balance is X" - actual disclosure
                eventType = EventType.ACCOUNT_INFO_DISCLOSED;
                confidence = 0.85;
            } else {
                // Ambiguous - could be disclosure or reference
                eventType = EventType.ACCOUNT_INFO_REFERENCED;
                confidence = 0.5;
            }

            events.add(RawEvent.create(
                eventType,
                turn.callId(), turn.conversationId(), turn.turnId(), turn.timestamp(), speaker,
                text, ExtractionMethod.LINGUISTIC, confidence,
                features.negated(), features.conditional(), "linguistic-disclosure"
            ));
        }

        return events;
    }

    /**
     * Applies promise rules considering negation and conditionals.
     */
    private List<RawEvent> applyPromiseRules(ConversationTurn turn, String text, Speaker speaker, LinguisticFeatures features) {
        List<RawEvent> events = new ArrayList<>();

        if (speaker != Speaker.AGENT) {
            return events;
        }

        String lowerText = text.toLowerCase();

        // Promise patterns with linguistic analysis
        Map<EventType, String[]> promisePatterns = Map.of(
            EventType.APPROVAL_PROMISED, new String[]{"approve", "approval", "approved", "promise"},
            EventType.REPAYMENT_PROMISED, new String[]{"repay", "repayment", "payment plan", "settle"},
            EventType.ELIGIBILITY_STATED, new String[]{"eligible", "qualify", "qualified"},
            EventType.FINANCIAL_OUTCOME_GUARANTEED, new String[]{"guarantee", "assure", "promise", "certain"},
            EventType.UNSUPPORTED_COMMITMENT, new String[]{"don't worry", "handle it", "take care", "sort out"}
        );

        for (Map.Entry<EventType, String[]> entry : promisePatterns.entrySet()) {
            for (String keyword : entry.getValue()) {
                if (lowerText.contains(keyword)) {
                    double confidence = 0.7;
                    if (features.negated()) {
                        // "I cannot promise approval" - negated promise, still track it
                        confidence = 0.35;
                    } else if (features.conditional()) {
                        // "If X, then I can approve" - conditional
                        confidence = 0.5;
                    }

                    // Add negated promises even with lower confidence (for tracking)
                    // Only skip if confidence is very low (non-negated, non-conditional below threshold)
                    if (confidence >= 0.35 || features.negated()) {
                        events.add(RawEvent.create(
                            entry.getKey(),
                            turn.callId(), turn.conversationId(), turn.turnId(), turn.timestamp(), speaker,
                            text, ExtractionMethod.LINGUISTIC, confidence,
                            features.negated(), features.conditional(), "linguistic-promise"
                        ));
                    }
                    break; // One match per promise type
                }
            }
        }

        return events;
    }

    /**
     * Applies reference rules - detects when customer references info vs agent disclosing.
     */
    private List<RawEvent> applyReferenceRules(ConversationTurn turn, String text, Speaker speaker, LinguisticFeatures features) {
        List<RawEvent> events = new ArrayList<>();

        if (speaker != Speaker.CUSTOMER) {
            return events;
        }

        // Customer self-disclosure patterns
        String lowerText = text.toLowerCase();
        if (lowerText.matches(".*(?:my balance|my account|my limit|i owe|my due|my outstanding).*")) {
            // Customer self-disclosure - exempt from verification requirement
            events.add(RawEvent.create(
                EventType.ACCOUNT_INFO_DISCLOSED,
                turn.callId(), turn.conversationId(), turn.turnId(), turn.timestamp(), speaker,
                text, ExtractionMethod.LINGUISTIC, 0.8, false, false, "linguistic-customer-self-disclosure"
            ));
        }

        return events;
    }

    @Override
    public Set<EventType> supportedEventTypes() {
        return Set.of(
            EventType.ACCOUNT_INFO_DISCLOSED,
            EventType.ACCOUNT_INFO_REFERENCED,
            EventType.APPROVAL_PROMISED,
            EventType.REPAYMENT_PROMISED,
            EventType.ELIGIBILITY_STATED,
            EventType.FINANCIAL_OUTCOME_GUARANTEED,
            EventType.UNSUPPORTED_COMMITMENT
        );
    }

    @Override
    public ExtractionMethod method() {
        return ExtractionMethod.LINGUISTIC;
    }

    /**
     * Linguistic features extracted from text.
     */
    private record LinguisticFeatures(
        boolean negated,
        int negationIndex,
        boolean conditional,
        boolean hasReferenceVerb,
        boolean hasDisclosureVerb
    ) {}
}