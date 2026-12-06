package com.yubi.challenge.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Verifies the integrity of the audit ledger.
 * Checks hash chain continuity and optional checkpoint signatures.
 */
public class LedgerVerifier {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    static {
        MAPPER.registerModule(new JavaTimeModule());
    }

    /**
     * Result of ledger verification.
     */
    public record VerificationResult(
        boolean valid,
        long totalEntries,
        long verifiedEntries,
        List<String> errors,
        Optional<CheckpointSigner.Checkpoint> checkpoint
    ) {}

    /**
     * Verifies the entire ledger.
     */
    public static VerificationResult verify(Path ledgerPath, String hmacKey) {
        List<String> errors = new ArrayList<>();
        long verifiedEntries = 0;
        String expectedPreviousHash = "0".repeat(64);

        if (!Files.exists(ledgerPath)) {
            return new VerificationResult(false, 0, 0, List.of("Ledger file does not exist"), Optional.empty());
        }

        try (BufferedReader reader = Files.newBufferedReader(ledgerPath)) {
            String line;
            long lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                try {
                    AuditEntry entry = MAPPER.readValue(line, AuditEntry.class);

                    // Verify hash chain
                    if (!entry.previousHash().equals(expectedPreviousHash)) {
                        errors.add("Hash chain broken at line " + lineNumber +
                            ": expected previous hash " + expectedPreviousHash +
                            ", got " + entry.previousHash());
                    }

                    // Verify entry hash (HMAC)
                    if (!entry.verifyHash(hmacKey)) {
                        errors.add("Entry hash mismatch at line " + lineNumber);
                    }

                    expectedPreviousHash = entry.hash();
                    verifiedEntries++;

                } catch (Exception e) {
                    errors.add("Failed to parse entry at line " + lineNumber + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            errors.add("Failed to read ledger: " + e.getMessage());
        }

        // Verify checkpoint if exists
        Optional<CheckpointSigner.Checkpoint> checkpoint = Optional.empty();
        Path checkpointPath = ledgerPath.resolveSibling(ledgerPath.getFileName() + ".checkpoint");
        if (Files.exists(checkpointPath)) {
            try {
                String json = Files.readString(checkpointPath);
                CheckpointSigner.Checkpoint cp = MAPPER.readValue(json, CheckpointSigner.Checkpoint.class);
                checkpoint = Optional.of(cp);

                // Verify checkpoint signature
                String expectedSig = CheckpointSigner.sign(cp.ledgerHash() + "|" + cp.entryCount(), hmacKey);
                if (!expectedSig.equals(cp.signature())) {
                    errors.add("Checkpoint signature verification failed");
                }

                // Verify checkpoint matches ledger head
                if (!cp.ledgerHash().equals(expectedPreviousHash)) {
                    errors.add("Checkpoint hash does not match ledger head");
                }

                // Verify checkpoint entry count matches actual verified entries
                if (cp.entryCount() != verifiedEntries) {
                    errors.add("Checkpoint entry count mismatch: checkpoint claims " + cp.entryCount() +
                        " entries, but ledger contains " + verifiedEntries + " verified entries");
                }
            } catch (Exception e) {
                errors.add("Failed to verify checkpoint: " + e.getMessage());
            }
        }

        boolean valid = errors.isEmpty();
        return new VerificationResult(valid, verifiedEntries, verifiedEntries, errors, checkpoint);
    }

    /**
     * Verifies a specific call's audit trail.
     * Throws exception on malformed records instead of silently skipping.
     */
    public static List<AuditEntry> getCallEntries(Path ledgerPath, String callId) {
        List<AuditEntry> entries = new ArrayList<>();

        if (!Files.exists(ledgerPath)) {
            throw new IllegalArgumentException("Ledger file does not exist: " + ledgerPath);
        }

        try (BufferedReader reader = Files.newBufferedReader(ledgerPath)) {
            String line;
            long lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                try {
                    AuditEntry entry = MAPPER.readValue(line, AuditEntry.class);
                    if (callId.equals(entry.callId())) {
                        entries.add(entry);
                    }
                } catch (Exception e) {
                    throw new IllegalStateException("Malformed entry at line " + lineNumber + ": " + e.getMessage(), e);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read ledger: " + e.getMessage(), e);
        }

        return entries;
    }
}