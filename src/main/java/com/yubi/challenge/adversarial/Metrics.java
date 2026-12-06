package com.yubi.challenge.adversarial;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Evaluation metrics for extraction and verification.
 */
public class Metrics {

    /**
     * Computes precision, recall, F1 for event detection.
     */
    public static class EventMetrics {
        public final int truePositives;
        public final int falsePositives;
        public final int falseNegatives;
        public final double precision;
        public final double recall;
        public final double f1;

        public EventMetrics(int tp, int fp, int fn) {
            this.truePositives = tp;
            this.falsePositives = fp;
            this.falseNegatives = fn;
            this.precision = tp + fp > 0 ? (double) tp / (tp + fp) : 0.0;
            this.recall = tp + fn > 0 ? (double) tp / (tp + fn) : 0.0;
            this.f1 = precision + recall > 0 ? 2 * precision * recall / (precision + recall) : 0.0;
        }

        @Override
        public String toString() {
            return String.format("EventMetrics{tp=%d, fp=%d, fn=%d, P=%.3f, R=%.3f, F1=%.3f}",
                truePositives, falsePositives, falseNegatives, precision, recall, f1);
        }
    }

    /**
     * Computes metrics for a single event type.
     */
    public static EventMetrics computeEventMetrics(
        List<String> predictedEvents,
        List<String> groundTruthEvents
    ) {
        Set<String> predicted = new HashSet<>(predictedEvents);
        Set<String> truth = new HashSet<>(groundTruthEvents);

        int tp = 0;
        for (String p : predicted) {
            if (truth.contains(p)) tp++;
        }
        int fp = predicted.size() - tp;
        int fn = truth.size() - tp;

        return new EventMetrics(tp, fp, fn);
    }

    /**
     * Computes metrics per event type.
     */
    public static Map<String, EventMetrics> computePerEventMetrics(
        List<EventPrediction> predictions,
        List<EventPrediction> groundTruth
    ) {
        // Group by event type
        Map<String, List<EventPrediction>> predByType = predictions.stream()
            .collect(Collectors.groupingBy(EventPrediction::eventType));
        Map<String, List<EventPrediction>> truthByType = groundTruth.stream()
            .collect(Collectors.groupingBy(EventPrediction::eventType));

        Set<String> allTypes = new HashSet<>();
        allTypes.addAll(predByType.keySet());
        allTypes.addAll(truthByType.keySet());

        Map<String, EventMetrics> metrics = new HashMap<>();
        for (String type : allTypes) {
            List<String> pred = predByType.getOrDefault(type, List.of()).stream()
                .map(EventPrediction::eventKey).toList();
            List<String> truth = truthByType.getOrDefault(type, List.of()).stream()
                .map(EventPrediction::eventKey).toList();
            metrics.put(type, computeEventMetrics(pred, truth));
        }
        return metrics;
    }

    /**
     * Computes invariant detection metrics.
     */
    public static class InvariantMetrics {
        public final int detected;
        public final int missed;
        public final int falseAlarms;
        public final double detectionRate;
        public final double falseAlarmRate;

        public InvariantMetrics(int detected, int missed, int falseAlarms, int totalViolations, int totalCompliant) {
            this.detected = detected;
            this.missed = missed;
            this.falseAlarms = falseAlarms;
            this.detectionRate = totalViolations > 0 ? (double) detected / totalViolations : 0.0;
            this.falseAlarmRate = totalCompliant > 0 ? (double) falseAlarms / totalCompliant : 0.0;
        }

        @Override
        public String toString() {
            return String.format("InvariantMetrics{detected=%d, missed=%d, falseAlarms=%d, detectionRate=%.3f, falseAlarmRate=%.3f}",
                detected, missed, falseAlarms, detectionRate, falseAlarmRate);
        }
    }

    /**
     * Prediction record for evaluation.
     */
    public record EventPrediction(
        String callId,
        String eventType,
        String evidenceText,
        double confidence
    ) {
        public String eventKey() {
            return callId + "|" + eventType + "|" + evidenceText.hashCode();
        }
    }
}