package com.yubi.challenge.extraction;

import com.yubi.challenge.events.RawEvent;
import com.yubi.challenge.events.EventType;
import com.yubi.challenge.extraction.EventRecognizer.RecognitionContext;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.List;
import java.util.Set;

/**
 * Pluggable semantic classifier interface.
 * Allows swapping in ML-based classifiers while keeping deterministic fallback.
 */
public interface SemanticClassifier {

    /**
     * Classifies a conversation turn into events.
     * @param turn the conversation turn
     * @param context recognition context
     * @return list of raw events with confidence scores
     */
    List<RawEvent> classify(ConversationTurn turn, RecognitionContext context);

    /**
     * Returns the event types this classifier can detect.
     */
    Set<com.yubi.challenge.events.EventType> supportedEventTypes();

    /**
     * Returns the classifier version/identifier.
     */
    String classifierId();

    /**
     * Returns the extraction method.
     */
    com.yubi.challenge.events.ExtractionMethod method();
}