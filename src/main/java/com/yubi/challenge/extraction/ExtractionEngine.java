package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Main extraction engine orchestrating all recognizers.
 * Processes conversation turns sequentially, maintaining per-call context.
 */
public class ExtractionEngine {

    private final SemanticClassifier classifier;
    private final EventNormalizer normalizer;
    private final double confirmedThreshold;
    private final double uncertainThreshold;

    // Per-call state
    private final Map<String, CallExtractionState> callStates = new ConcurrentHashMap<>();

    public ExtractionEngine(SemanticClassifier classifier,
                            EventNormalizer normalizer,
                            double confirmedThreshold,
                            double uncertainThreshold) {
        this.classifier = classifier;
        this.normalizer = normalizer;
        this.confirmedThreshold = confirmedThreshold;
        this.uncertainThreshold = uncertainThreshold;
    }

    /**
     * Processes a single conversation turn.
     * @return normalized events for this turn
     */
    public List<NormalizedEvent> processTurn(ConversationTurn turn) {
        String callId = turn.callId();

        // Get or create call state
        CallExtractionState state = callStates.computeIfAbsent(callId, CallExtractionState::new);

        // Add turn to history
        state.addTurn(turn);

        // Create recognition context
        RecognitionContextImpl context = new RecognitionContextImpl(
            callId,
            turn.conversationId(),
            state.getPreviousTurns(10), // Last 10 turns for context
            state.getAllEvents()
        );

        // Classify
        List<RawEvent> rawEvents = classifier.classify(turn, context);

        // Store raw events in state
        state.addEvents(rawEvents);

        // Normalize (this will also apply thresholds)
        return normalizer.normalizeForCall(callId, rawEvents);
    }

    /**
     * Processes a full conversation (list of turns).
     * @return all normalized events for the conversation
     */
    public List<NormalizedEvent> processConversation(List<ConversationTurn> turns) {
        List<NormalizedEvent> allNormalized = new ArrayList<>();
        for (ConversationTurn turn : turns) {
            allNormalized.addAll(processTurn(turn));
        }
        return allNormalized;
    }

    /**
     * Gets all normalized events for a call.
     */
    public List<NormalizedEvent> getCallEvents(String callId) {
        CallExtractionState state = callStates.get(callId);
        if (state == null) {
            return List.of();
        }
        return normalizer.normalizeForCall(callId, state.getAllEvents());
    }

    /**
     * Resets state for a call (useful for testing).
     */
    public void resetCall(String callId) {
        callStates.remove(callId);
    }

    /**
     * Resets all state.
     */
    public void resetAll() {
        callStates.clear();
    }

    public double getConfirmedThreshold() {
        return confirmedThreshold;
    }

    public double getUncertainThreshold() {
        return uncertainThreshold;
    }

    /**
     * Per-call extraction state.
     */
    private static class CallExtractionState {
        private final List<ConversationTurn> turns = new ArrayList<>();
        private final List<RawEvent> events = new ArrayList<>();

        CallExtractionState(String callId) {}

        void addTurn(ConversationTurn turn) {
            turns.add(turn);
        }

        List<ConversationTurn> getPreviousTurns(int max) {
            if (max <= 0 || turns.isEmpty()) {
                return List.of();
            }
            int from = Math.max(0, turns.size() - max);
            return turns.subList(from, turns.size());
        }

        void addEvents(List<RawEvent> newEvents) {
            events.addAll(newEvents);
        }

        List<RawEvent> getAllEvents() {
            return List.copyOf(events);
        }
    }
}