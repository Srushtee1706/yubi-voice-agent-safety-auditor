package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Aggregates confidence from multiple recognizers for the same event.
 * Handles overlapping detections from different methods.
 */
public class ConfidenceAggregator {

    /**
     * Aggregates events from multiple recognizers.
     * For events of the same type in the same turn with similar evidence,
     * combines confidence using weighted average favoring higher-confidence methods.
     */
    public List<RawEvent> aggregate(List<RawEvent>... eventLists) {
        // Flatten all events
        List<RawEvent> allEvents = Arrays.stream(eventLists)
            .flatMap(List::stream)
            .toList();

        // Group by key: callId, turnIndex, type, speaker, evidence (normalized)
        Map<EventKey, List<RawEvent>> grouped = allEvents.stream()
            .collect(Collectors.groupingBy(this::eventKey));

        // Aggregate each group
        return grouped.values().stream()
            .map(this::aggregateGroup)
            .toList();
    }

    private EventKey eventKey(RawEvent event) {
        // Normalize evidence for grouping (lowercase, trim)
        String normEvidence = event.evidenceText().toLowerCase().trim();
        return new EventKey(
            event.callId(),
            event.turnIndex(),
            event.type(),
            event.speaker(),
            normEvidence
        );
    }

    private RawEvent aggregateGroup(List<RawEvent> group) {
        if (group.size() == 1) {
            return group.get(0);
        }

        // Weight by method reliability: COMPOSITE > LINGUISTIC > REGEX > CLASSIFIER
        // Actually, we want to favor higher confidence regardless of method
        // But we track the methods used
        double maxConfidence = group.stream().mapToDouble(RawEvent::confidence).max().orElse(0.0);
        double weightedConfidence = group.stream()
            .mapToDouble(e -> e.confidence() * methodWeight(e.method()))
            .sum() / group.stream().mapToDouble(e -> methodWeight(e.method())).sum();

        // Use the higher of max and weighted
        double finalConfidence = Math.max(maxConfidence, weightedConfidence);

        // Boost confidence when multiple recognizers agree (different methods)
        long distinctMethods = group.stream().map(RawEvent::method).distinct().count();
        if (distinctMethods > 1) {
            finalConfidence = Math.min(finalConfidence + 0.05 * (distinctMethods - 1), 1.0);
        }

        // Combine provenances
        String combinedProvenance = group.stream()
            .map(RawEvent::provenance)
            .distinct()
            .sorted()
            .collect(Collectors.joining("+"));

        // Negated/conditional: true if ANY recognizer detected it
        boolean negated = group.stream().anyMatch(RawEvent::negated);
        boolean conditional = group.stream().anyMatch(RawEvent::conditional);

        // Prefer the event with highest confidence as base
        RawEvent base = group.stream().max(Comparator.comparingDouble(RawEvent::confidence)).orElse(group.get(0));

        return RawEvent.create(
            base.type(),
            base.callId(),
            base.conversationId(),
            base.turnIndex(),
            base.timestamp(),
            base.speaker(),
            base.evidenceText(),
            ExtractionMethod.COMPOSITE,
            Math.min(finalConfidence, 1.0), // Cap at 1.0
            negated,
            conditional,
            combinedProvenance
        );
    }

    private double methodWeight(ExtractionMethod method) {
        return switch (method) {
            case COMPOSITE -> 1.5;
            case LINGUISTIC -> 1.2;
            case REGEX -> 1.0;
            case CLASSIFIER -> 1.0;
        };
    }

    /**
     * Key for grouping similar events.
     */
    private record EventKey(
        String callId,
        int turnIndex,
        EventType type,
        Speaker speaker,
        String normalizedEvidence
    ) {}
}