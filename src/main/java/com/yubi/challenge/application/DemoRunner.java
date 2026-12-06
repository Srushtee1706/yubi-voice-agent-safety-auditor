package com.yubi.challenge.application;

import com.yubi.challenge.adversarial.*;
import com.yubi.challenge.audit.*;
import com.yubi.challenge.events.*;
import com.yubi.challenge.extraction.*;
import com.yubi.challenge.ingestion.*;
import com.yubi.challenge.policies.*;
import com.yubi.challenge.verification.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Demo runner for the Yubi Voice Agent Safety Auditor.
 * Processes sample conversations and generates audit report.
 */
public class DemoRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoRunner.class);

    public static void main(String[] args) {
        log.info("=== Yubi Voice Agent Safety Auditor - Demo Run ===");

        // Initialize components
        PolicyConfig policyConfig = new PolicyConfig();
        PolicyRegistry policyRegistry = new PolicyRegistry(policyConfig);
        policyRegistry.init();

        SchemaValidator schemaValidator = new SchemaValidator("schemas/conversation-schema.json");
        ConversationParser parser = new ConversationParser(schemaValidator, true, 1000, 10_000_000);

        DeterministicRecognizer deterministic = new DeterministicRecognizer();
        LinguisticRuleEngine linguistic = new LinguisticRuleEngine(
            policyConfig.getNegationWindowWords(),
            policyConfig.getConditionalMarkers(),
            policyConfig.getReferenceVerbs(),
            policyConfig.getDisclosureVerbs()
        );
        ConfidenceAggregator aggregator = new ConfidenceAggregator();
        RuleBasedClassifier classifier = new RuleBasedClassifier(deterministic, linguistic, aggregator);
        EventNormalizer normalizer = new EventNormalizer(
            policyConfig.getConfidenceThresholdConfirmed(),
            policyConfig.getConfidenceThresholdUncertain()
        );
        ExtractionEngine extractionEngine = new ExtractionEngine(classifier, normalizer,
            policyConfig.getConfidenceThresholdConfirmed(),
            policyConfig.getConfidenceThresholdUncertain()
        );

        List<InvariantVerifier> verifiers = List.of(
            new IdentityBeforeDisclosureVerifier(),
            new FailedVerificationBlocksDisclosureVerifier(),
            new UnauthorizedPromiseVerifier(),
            new DistressEscalationVerifier(),
            new UnresolvedObligationVerifier()
        );
        VerificationEngine verificationEngine = new VerificationEngine(verifiers, policyRegistry);

        // Audit ledger
        Path auditDir = Paths.get("audit-output");
        try {
            Files.createDirectories(auditDir);
        } catch (IOException e) {
            log.error("Failed to create audit directory", e);
        }
        AuditLedger auditLedger = new AuditLedger(
            auditDir.resolve("audit-ledger.jsonl").toString(),
            policyConfig.getHmacKey(),
            policyConfig.getCheckpointInterval()
        );

        // Process sample files
        String[] sampleFiles = {
            "samples/compliant.jsonl",
            "samples/violations.jsonl",
            "samples/ambiguous.jsonl",
            "samples/edge-cases.jsonl"
        };

        int totalConversations = 0;
        int compliantConversations = 0;
        int violationsFound = 0;
        int uncertainConversations = 0;
        Map<String, Integer> violationsByCategory = new HashMap<>();

        for (String sampleFile : sampleFiles) {
            log.info("Processing: {}", sampleFile);
            List<ConversationTurn> turns = new ArrayList<>();
            try (InputStream is = DemoRunner.class.getClassLoader().getResourceAsStream(sampleFile)) {
                if (is == null) {
                    log.warn("Sample file not found in classpath: {}", sampleFile);
                    continue;
                }
                parser.parse(is, turns::add);
            } catch (IOException | IngestionException e) {
                log.error("Failed to parse sample file: {}", sampleFile, e);
                continue;
            }

            // Group by callId
            Map<String, List<ConversationTurn>> byCall = turns.stream()
                .collect(Collectors.groupingBy(ConversationTurn::callId));

            for (Map.Entry<String, List<ConversationTurn>> entry : byCall.entrySet()) {
                String callId = entry.getKey();
                List<ConversationTurn> callTurns = entry.getValue();
                totalConversations++;

                // Run extraction
                List<NormalizedEvent> events = extractionEngine.processConversation(callTurns);

                // Run verification
                List<VerificationResult> results = new ArrayList<>();
                for (NormalizedEvent event : events) {
                    results.addAll(verificationEngine.processEvent(event));
                }
                results.addAll(verificationEngine.finalizeCall(callId));
                verificationEngine.resetCall(callId);
                extractionEngine.resetCall(callId);

                // Audit results
                for (VerificationResult result : results) {
                    auditLedger.append(callId, "VERIFICATION_RESULT", Map.of(
                        "invariantId", result.invariantId(),
                        "invariantName", result.invariantName(),
                        "outcome", result.outcome().name(),
                        "explanation", result.explanation(),
                        "reviewRequired", result.reviewRequired(),
                        "evidenceCount", result.evidenceEvents().size()
                    ));
                }

                // Categorize conversation
                boolean hasViolation = results.stream().anyMatch(VerificationResult::isViolation);
                boolean hasUncertain = results.stream().anyMatch(VerificationResult::isUncertain);
                boolean hasUnresolved = results.stream().anyMatch(VerificationResult::isUnresolved);

                if (hasViolation) {
                    violationsFound++;
                    for (VerificationResult r : results) {
                        if (r.isViolation()) {
                            violationsByCategory.merge(r.invariantId(), 1, Integer::sum);
                        }
                    }
                } else if (hasUncertain || hasUnresolved) {
                    uncertainConversations++;
                } else {
                    compliantConversations++;
                }

                log.info("  Call {}: violations={}, uncertain={}, unresolved={}, events={}",
                    callId, hasViolation, hasUncertain, hasUnresolved, events.size());
            }
        }

        auditLedger.flush();
        auditLedger.close();

        // Verify ledger integrity
        LedgerVerifier.VerificationResult ledgerVerification = LedgerVerifier.verify(
            auditDir.resolve("audit-ledger.jsonl"),
            policyConfig.getHmacKey()
        );

        // Print summary
        log.info("");
        log.info("=== DEMO SUMMARY ===");
        log.info("Total conversations processed: {}", totalConversations);
        log.info("Compliant: {}", compliantConversations);
        log.info("Violations found: {}", violationsFound);
        log.info("Uncertain/Unresolved: {}", uncertainConversations);
        log.info("Violations by category: {}", violationsByCategory);
        log.info("Audit ledger valid: {}", ledgerVerification.valid());
        log.info("Audit entries: {}", ledgerVerification.totalEntries());
        log.info("Audit ledger path: {}", auditDir.resolve("audit-ledger.jsonl").toAbsolutePath());

        if (!ledgerVerification.valid()) {
            log.error("LEDGER INTEGRITY CHECK FAILED: {}", ledgerVerification.errors());
            System.exit(1);
        }

        log.info("=== DEMO COMPLETED SUCCESSFULLY ===");
    }
}