package com.yubi.challenge.extraction;

import com.yubi.challenge.events.RawEvent;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.Collections;
import java.util.List;

/**
 * Default implementation of RecognitionContext.
 */
public class RecognitionContextImpl implements EventRecognizer.RecognitionContext {

    private final String callId;
    private final String conversationId;
    private final List<ConversationTurn> previousTurns;
    private final List<RawEvent> previousEvents;

    public RecognitionContextImpl(String callId, String conversationId,
                                  List<ConversationTurn> previousTurns,
                                  List<RawEvent> previousEvents) {
        this.callId = callId;
        this.conversationId = conversationId;
        this.previousTurns = previousTurns != null ? List.copyOf(previousTurns) : List.of();
        this.previousEvents = previousEvents != null ? List.copyOf(previousEvents) : List.of();
    }

    @Override
    public List<ConversationTurn> getPreviousTurns(int maxTurns) {
        if (maxTurns <= 0 || previousTurns.isEmpty()) {
            return List.of();
        }
        int fromIndex = Math.max(0, previousTurns.size() - maxTurns);
        return previousTurns.subList(fromIndex, previousTurns.size());
    }

    @Override
    public List<RawEvent> getPreviousEvents() {
        return previousEvents;
    }

    @Override
    public String getCallId() {
        return callId;
    }

    @Override
    public String getConversationId() {
        return conversationId;
    }

    /**
     * Creates an empty context for the first turn.
     */
    public static RecognitionContextImpl empty(String callId, String conversationId) {
        return new RecognitionContextImpl(callId, conversationId, List.of(), List.of());
    }
}