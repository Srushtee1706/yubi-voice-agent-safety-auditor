package com.yubi.challenge.events;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Normalizes raw events into a consistent, ordered, deduplicated stream.
 * Handles:
 * - Deterministic ordering
 * - Deduplication (keeps highest confidence)
 * - Missing timestamp handling
 * - Repeated events
 * - Out-of-order input
 */
public final class EventNormalizer {

    private final double confirmedThreshold;
    private final double uncertainThreshold;

    public EventNormalizer(double confirmedThreshold, double uncertainThreshold) {
        if (confirmedThreshold <= uncertainThreshold) {
            throw new IllegalArgumentException("confirmedThreshold must be > uncertainThreshold");
        }
        if (confirmedThreshold < 0 || confirmedThreshold > 1 || uncertainThreshold < 0 || uncertainThreshold > 1) {
            throw new IllegalArgumentException("Thresholds must be in [0, 1]");
        }
        this.confirmedThreshold = confirmedThreshold;
        this.uncertainThreshold = uncertainThreshold;
    }

    /**
     * Normalizes a collection of raw events.
     * @param rawEvents raw events (may be unordered, contain duplicates)
     * @return sorted, deduplicated list of normalized events
     */
    public List<NormalizedEvent> normalize(Collection<RawEvent> rawEvents) {
        if (rawEvents == null || rawEvents.isEmpty()) {
            return List.of();
        }

        // Step 1: Assign outcomes based on confidence
        List<NormalizedEvent> withOutcomes = rawEvents.stream()
            .map(raw -> NormalizedEvent.fromRawEvent(raw, raw.getOutcome(confirmedThreshold, uncertainThreshold)))
            .filter(NormalizedEvent::isVerifiable) // Filter out NO_EVENT
            .toList();

        // Step 2: Handle missing timestamps - assign based on turn index order
        // For events with null timestamp, we assign a synthetic timestamp
        // that preserves turn order but sorts after real timestamps in same turn
        Instant baseTime = withOutcomes.stream()
            .map(NormalizedEvent::timestamp)
            .filter(Objects::nonNull)
            .min(Instant::compareTo)
            .orElse(Instant.EPOCH);

        List<NormalizedEvent> withTimestamps = new ArrayList<>(withOutcomes.size());
        Map<Integer, Integer> turnCounter = new HashMap<>();

        for (NormalizedEvent event : withOutcomes) {
            Instant ts = event.timestamp();
            if (ts == null) {
                int turn = event.turnIndex();
                int counter = turnCounter.getOrDefault(turn, 0);
                turnCounter.put(turn, counter + 1);
                // Synthetic timestamp: base + turn * 1hr + counter * 1ms
                ts = baseTime.plusSeconds((long) turn * 3600).plusMillis(counter);
            }
            // Rebuild with assigned timestamp if it was null
            if (event.timestamp() == null) {
                withTimestamps.add(new NormalizedEvent(
                    event.eventId(), event.type(), event.callId(), event.conversationId(),
                    event.turnIndex(), ts, event.speaker(), event.evidenceText(),
                    event.method(), event.confidence(), event.negated(), event.conditional(),
                    event.provenance(), event.outcome()
                ));
            } else {
                withTimestamps.add(event);
            }
        }

        // Step 3: Sort deterministically
        withTimestamps.sort(NormalizedEvent.ORDERING);

        // Step 4: Deduplicate - same callId, turnIndex, type, speaker, evidence
        // Keep the one with highest confidence
        return withTimestamps.stream()
            .collect(Collectors.groupingBy(
                e -> new DedupKey(e.callId(), e.turnIndex(), e.type(), e.speaker(), e.evidenceText()),
                Collectors.maxBy(Comparator.comparingDouble(NormalizedEvent::confidence))
            ))
            .values().stream()
            .filter(Optional::isPresent)
            .map(Optional::get)
            .sorted(NormalizedEvent.ORDERING)
            .toList();
    }

    /**
     * Normalizes events for a single call (optimization for per-call processing).
     */
    public List<NormalizedEvent> normalizeForCall(String callId, Collection<RawEvent> rawEvents) {
        return normalize(rawEvents.stream()
            .filter(e -> callId.equals(e.callId()))
            .toList());
    }

    public double getConfirmedThreshold() {
        return confirmedThreshold;
    }

    public double getUncertainThreshold() {
        return uncertainThreshold;
    }

    /**
     * Key for deduplication: callId, turnIndex, type, speaker, evidenceText.
     * Does not include confidence, eventId, or timestamp.
     */
    private record DedupKey(
        String callId,
        int turnIndex,
        EventType type,
        Speaker speaker,
        String evidenceText
    ) {}
}