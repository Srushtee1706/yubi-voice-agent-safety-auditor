package com.yubi.challenge.application;

import com.yubi.challenge.audit.*;
import com.yubi.challenge.events.*;
import com.yubi.challenge.extraction.*;
import com.yubi.challenge.ingestion.*;
import com.yubi.challenge.policies.*;
import com.yubi.challenge.verification.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Command-line interface for batch processing conversation transcripts.
 * Usage: java -jar yubi-voice-auditor.jar <input-file> [output-dir]
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.yubi.challenge")
public class AuditCLI implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AuditCLI.class);

    @Autowired
    private PolicyRegistry policyRegistry;

    @Autowired
    private PolicyConfig policyConfig;

    public static void main(String[] args) {
        SpringApplication.run(AuditCLI.class, args);
    }

    @Override
    public void run(String... args) {
        if (args.length < 1) {
            printUsage();
            System.exit(1);
        }

        Path inputPath = Paths.get(args[0]);
        Path outputDir = args.length > 1 ? Paths.get(args[1]) : Paths.get("audit-output");

        if (!Files.exists(inputPath)) {
            log.error("Input file not found: {}", inputPath);
            System.exit(1);
        }

        try {
            Files.createDirectories(outputDir);
        } catch (IOException e) {
            log.error("Failed to create output directory", e);
            System.exit(1);
        }

        // PolicyRegistry is already initialized via @PostConstruct
        // Use injected policyConfig (bound from YAML via @ConfigurationProperties)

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

        AuditLedger auditLedger = new AuditLedger(
            outputDir.resolve("audit-ledger.jsonl").toString(),
            policyConfig.getHmacKey(),
            policyConfig.getCheckpointInterval()
        );

        // Parse input
        log.info("Parsing input: {}", inputPath);
        List<ConversationTurn> turns = new ArrayList<>();
        try (InputStream is = Files.newInputStream(inputPath)) {
            parser.parse(is, turns::add);
        } catch (IOException | IngestionException e) {
            log.error("Failed to parse input", e);
            System.exit(1);
        }

        // Group by callId
        Map<String, List<ConversationTurn>> byCall = turns.stream()
            .collect(java.util.stream.Collectors.groupingBy(ConversationTurn::callId));

        log.info("Found {} conversations", byCall.size());

        // Process each call
        int totalCalls = 0;
        int violations = 0;
        int uncertain = 0;
        int compliant = 0;

        for (Map.Entry<String, List<ConversationTurn>> entry : byCall.entrySet()) {
            String callId = entry.getKey();
            List<ConversationTurn> callTurns = entry.getValue();
            totalCalls++;

            // Extraction
            List<NormalizedEvent> events = extractionEngine.processConversation(callTurns);

            // Verification
            List<VerificationResult> results = new ArrayList<>();
            for (NormalizedEvent event : events) {
                results.addAll(verificationEngine.processEvent(event));
            }
            results.addAll(verificationEngine.finalizeCall(callId));
            verificationEngine.resetCall(callId);
            extractionEngine.resetCall(callId);

            // Audit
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

            // Categorize
            boolean hasViolation = results.stream().anyMatch(VerificationResult::isViolation);
            boolean hasUncertain = results.stream().anyMatch(VerificationResult::isUncertain);
            boolean hasUnresolved = results.stream().anyMatch(VerificationResult::isUnresolved);

            if (hasViolation) violations++;
            else if (hasUncertain || hasUnresolved) uncertain++;
            else compliant++;

            log.info("Call {}: events={}, violations={}, uncertain={}, unresolved={}",
                callId, events.size(), hasViolation, hasUncertain, hasUnresolved);
        }

        auditLedger.flush();
        auditLedger.close();

        // Verify ledger
        LedgerVerifier.VerificationResult ledgerCheck = LedgerVerifier.verify(
            outputDir.resolve("audit-ledger.jsonl"),
            policyConfig.getHmacKey()
        );

        // Summary
        log.info("");
        log.info("=== AUDIT SUMMARY ===");
        log.info("Total calls: {}", totalCalls);
        log.info("Compliant: {}", compliant);
        log.info("Violations: {}", violations);
        log.info("Uncertain/Unresolved: {}", uncertain);
        log.info("Audit ledger valid: {}", ledgerCheck.valid());
        log.info("Audit entries: {}", ledgerCheck.totalEntries());
        log.info("Output directory: {}", outputDir.toAbsolutePath());

        if (!ledgerCheck.valid()) {
            log.error("Ledger integrity check failed!");
            System.exit(1);
        }
    }

    private void printUsage() {
        System.out.println("""
            Yubi Voice Agent Safety Auditor - CLI

            Usage: java -jar yubi-voice-auditor.jar <input-file.jsonl> [output-directory]

            Input file format: JSONL with conversation turns
            Required fields: callId, conversationId, turnId, timestamp, speaker, text

            Example:
              java -jar yubi-voice-auditor.jar conversations.jsonl audit-output/
            """);
    }
}