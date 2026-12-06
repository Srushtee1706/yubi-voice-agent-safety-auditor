package com.yubi.challenge.extraction;

import com.yubi.challenge.events.RawEvent;
import com.yubi.challenge.events.EventType;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.List;
import java.util.Set;

/**
 * Interface for event recognizers.
 * Each recognizer specializes in detecting specific event types from conversation turns.
 */
public interface EventRecognizer {

    /**
     * Recognizes events in a conversation turn.
     * @param turn the conversation turn to analyze
     * @param context context from previous turns in the same call
     * @return list of raw events detected (may be empty)
     */
    List<RawEvent> recognize(ConversationTurn turn, RecognitionContext context);

    /**
     * Returns the event types this recognizer can detect.
     */
    Set<com.yubi.challenge.events.EventType> supportedEventTypes();

    /**
     * Returns the extraction method identifier.
     */
    com.yubi.challenge.events.ExtractionMethod method();

    /**
     * Context for event recognition, providing access to conversation history.
     */
    interface RecognitionContext {
        /**
         * Returns previous turns in the same call (most recent first).
         */
        List<ConversationTurn> getPreviousTurns(int maxTurns);

        /**
         * Returns all previous raw events in the same call.
         */
        List<RawEvent> getPreviousEvents();

        /**
         * Returns the call ID.
         */
        String getCallId();

        /**
         * Returns the conversation ID.
         */
        String getConversationId();
    }
}