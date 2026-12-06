package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.extraction.EventRecognizer.RecognitionContext;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;

/**
 * Default rule-based semantic classifier.
 * Combines deterministic and linguistic recognition with confidence aggregation.
 * Can be replaced with ML-based classifier without changing the pipeline.
 */
public class RuleBasedClassifier implements SemanticClassifier {

    private final DeterministicRecognizer deterministicRecognizer;
    private final LinguisticRuleEngine linguisticEngine;
    private final ConfidenceAggregator confidenceAggregator;

    public RuleBasedClassifier(DeterministicRecognizer deterministicRecognizer,
                               LinguisticRuleEngine linguisticEngine,
                               ConfidenceAggregator confidenceAggregator) {
        this.deterministicRecognizer = deterministicRecognizer;
        this.linguisticEngine = linguisticEngine;
        this.confidenceAggregator = confidenceAggregator;
    }

    @Override
    public List<RawEvent> classify(ConversationTurn turn, RecognitionContext context) {
        // Run both recognizers
        List<RawEvent> deterministicEvents = deterministicRecognizer.recognize(turn, context);
        List<RawEvent> linguisticEvents = linguisticEngine.recognize(turn, context);

        // Combine and aggregate confidence for overlapping events
        return confidenceAggregator.aggregate(deterministicEvents, linguisticEvents);
    }

    @Override
    public Set<EventType> supportedEventTypes() {
        Set<EventType> types = new HashSet<>();
        types.addAll(deterministicRecognizer.supportedEventTypes());
        types.addAll(linguisticEngine.supportedEventTypes());
        return types;
    }

    @Override
    public String classifierId() {
        return "rule-based-v1";
    }

    @Override
    public ExtractionMethod method() {
        return ExtractionMethod.COMPOSITE;
    }
}