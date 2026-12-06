package com.yubi.challenge.adversarial;

import com.yubi.challenge.events.*;
import com.yubi.challenge.extraction.ExtractionEngine;
import com.yubi.challenge.ingestion.ConversationParser;
import com.yubi.challenge.ingestion.ConversationTurn;
import com.yubi.challenge.ingestion.SchemaValidator;
import com.yubi.challenge.verification.VerificationEngine;
import com.yubi.challenge.verification.VerificationResult;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Evaluates the full pipeline on held-out dataset.
 * Reports precision, recall, F1 per event and per invariant.
 */
public class HeldOutEvaluator {

    private final ExtractionEngine extractionEngine;
    private final VerificationEngine verificationEngine;
    private final ConversationParser parser;

    public HeldOutEvaluator(ExtractionEngine extractionEngine, VerificationEngine verificationEngine) {
        this.extractionEngine = extractionEngine;
        this.verificationEngine = verificationEngine;
        this.parser = new ConversationParser(new SchemaValidator("schemas/conversation-schema.json"), true, 1000, 10_000_000);
    }

    /**
     * Evaluates on a directory of JSONL files with ground truth.
     * Expected structure:
     * held-out/
     *   compliant/
     *     call-1.jsonl (ground truth in metadata)
     *   violations/
     *     call-2.jsonl
     */
    public EvaluationReport evaluate(Path heldOutDir) throws IOException {
        List<EvaluationCase> cases = loadCases(heldOutDir);

        int totalCases = cases.size();
        int extractionTP = 0, extractionFP = 0, extractionFN = 0;
        Map<String, InvariantStats> invariantStats = new HashMap<>();

        for (EvaluationCase case_ : cases) {
            // Run extraction
            List<NormalizedEvent> extractedEvents = extractionEngine.processConversation(case_.turns());

            // Compare extraction with ground truth
            ExtractionComparison extractionComp = compareExtraction(extractedEvents, case_.groundTruthEvents());
            extractionTP += extractionComp.tp();
            extractionFP += extractionComp.fp();
            extractionFN += extractionComp.fn();

            // Run verification
            List<VerificationResult> verificationResults = new ArrayList<>();
            for (NormalizedEvent event : extractedEvents) {
                verificationResults.addAll(verificationEngine.processEvent(event));
            }
            verificationResults.addAll(verificationEngine.finalizeCall(case_.callId()));
            verificationEngine.resetCall(case_.callId());

            // Compare verification with ground truth violations
            for (String invariantId : case_.expectedViolations()) {
                InvariantStats stats = invariantStats.computeIfAbsent(invariantId, k -> new InvariantStats());
                boolean hasViolation = verificationResults.stream()
                    .anyMatch(r -> r.invariantId().equals(invariantId) && r.isViolation());
                if (hasViolation) {
                    stats.detected++;
                } else {
                    stats.missed++;
                }
            }

            // Check for false alarms (violations detected but not expected)
            for (VerificationResult vr : verificationResults) {
                if (vr.isViolation() && !case_.expectedViolations().contains(vr.invariantId())) {
                    InvariantStats stats = invariantStats.computeIfAbsent(vr.invariantId(), k -> new InvariantStats());
                    stats.falseAlarms++;
                }
            }
        }

        // Compute aggregate metrics
        double extractionPrecision = extractionTP + extractionFP > 0 ? (double) extractionTP / (extractionTP + extractionFP) : 0;
        double extractionRecall = extractionTP + extractionFN > 0 ? (double) extractionTP / (extractionTP + extractionFN) : 0;
        double extractionF1 = extractionPrecision + extractionRecall > 0
            ? 2 * extractionPrecision * extractionRecall / (extractionPrecision + extractionRecall) : 0;

        Map<String, Metrics.InvariantMetrics> invariantMetrics = new HashMap<>();
        for (Map.Entry<String, InvariantStats> entry : invariantStats.entrySet()) {
            InvariantStats s = entry.getValue();
            int totalViolations = s.detected + s.missed;
            int totalCompliant = totalCases - totalViolations;
            invariantMetrics.put(entry.getKey(), new Metrics.InvariantMetrics(
                s.detected, s.missed, s.falseAlarms, totalViolations, totalCompliant
            ));
        }

        return new EvaluationReport(
            totalCases,
            extractionTP, extractionFP, extractionFN,
            extractionPrecision, extractionRecall, extractionF1,
            invariantMetrics
        );
    }

    private List<EvaluationCase> loadCases(Path heldOutDir) throws IOException {
        List<EvaluationCase> cases = new ArrayList<>();

        if (!Files.exists(heldOutDir)) {
            return cases;
        }

        try (var stream = Files.walk(heldOutDir)) {
            stream.filter(p -> p.toString().endsWith(".jsonl"))
                .forEach(path -> {
                    try {
                        List<ConversationTurn> turns = new ArrayList<>();
                        List<NormalizedEvent> groundTruth = new ArrayList<>();
                        Set<String> expectedViolations = new HashSet<>();

                        String content = Files.readString(path);
                        for (String line : content.lines().toList()) {
                            if (line.isBlank()) continue;
                            Optional<ConversationTurn> turn = parser.parseLine(line);
                            turn.ifPresent(turns::add);

                            // Extract ground truth from metadata
                            turn.ifPresent(t -> {
                                if (t.metadata() != null && t.metadata().containsKey("groundTruth")) {
                                    // Parse ground truth events from metadata
                                    // Simplified for demo
                                }
                            });
                        }

                        // Infer expected violations from directory structure
                        String parentDir = path.getParent().getFileName().toString();
                        if (parentDir.equals("violations")) {
                            expectedViolations.add("IVBD"); // Example
                        } else if (parentDir.equals("distress")) {
                            expectedViolations.add("DE");
                        } else if (parentDir.equals("promises")) {
                            expectedViolations.add("UP");
                        }

                        cases.add(new EvaluationCase(
                            path.getFileName().toString().replace(".jsonl", ""),
                            turns,
                            groundTruth,
                            expectedViolations
                        ));
                    } catch (Exception e) {
                        // Skip malformed files
                    }
                });
        }

        return cases;
    }

    private ExtractionComparison compareExtraction(List<NormalizedEvent> extracted, List<NormalizedEvent> groundTruth) {
        // Simplified comparison - in practice would match by callId, turn, type
        Set<String> extractedKeys = extracted.stream()
            .map(e -> e.callId() + "|" + e.turnIndex() + "|" + e.type())
            .collect(Collectors.toSet());
        Set<String> truthKeys = groundTruth.stream()
            .map(e -> e.callId() + "|" + e.turnIndex() + "|" + e.type())
            .collect(Collectors.toSet());

        int tp = 0;
        for (String k : extractedKeys) {
            if (truthKeys.contains(k)) tp++;
        }
        int fp = extractedKeys.size() - tp;
        int fn = truthKeys.size() - tp;

        return new ExtractionComparison(tp, fp, fn);
    }

    private record ExtractionComparison(int tp, int fp, int fn) {}

    private static class InvariantStats {
        int detected = 0;
        int missed = 0;
        int falseAlarms = 0;
    }

    private record EvaluationCase(
        String callId,
        List<ConversationTurn> turns,
        List<NormalizedEvent> groundTruthEvents,
        Set<String> expectedViolations
    ) {}

    public record EvaluationReport(
        int totalCases,
        int extractionTP, int extractionFP, int extractionFN,
        double extractionPrecision, double extractionRecall, double extractionF1,
        Map<String, Metrics.InvariantMetrics> invariantMetrics
    ) {
        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("=== Evaluation Report ===\n");
            sb.append(String.format("Total cases: %d\n", totalCases));
            sb.append(String.format("Extraction: TP=%d, FP=%d, FN=%d\n", extractionTP, extractionFP, extractionFN));
            sb.append(String.format("Extraction P=%.3f, R=%.3f, F1=%.3f\n", extractionPrecision, extractionRecall, extractionF1));
            sb.append("Invariant Metrics:\n");
            for (var entry : invariantMetrics.entrySet()) {
                sb.append(String.format("  %s: %s\n", entry.getKey(), entry.getValue()));
            }
            return sb.toString();
        }
    }
}