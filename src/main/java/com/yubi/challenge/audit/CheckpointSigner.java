package com.yubi.challenge.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.Base64;

/**
 * Writes and verifies signed checkpoints for the audit ledger.
 * Checkpoints provide tamper-evidence for the hash chain.
 */
public class CheckpointSigner {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    static {
        MAPPER.registerModule(new JavaTimeModule());
    }

    /**
     * Checkpoint record.
     */
    public record Checkpoint(
        String ledgerHash,
        Instant timestamp,
        long entryCount,
        String signature
    ) {}

    /**
     * Writes a checkpoint file.
     * @param ledgerPath path to the ledger file
     * @param ledgerHash current head hash of the ledger
     * @param hmacKey HMAC key for signing
     * @param entryCount current number of entries in the ledger
     */
    public static void writeCheckpoint(Path ledgerPath, String ledgerHash, String hmacKey, long entryCount) throws IOException {
        Path checkpointPath = ledgerPath.resolveSibling(ledgerPath.getFileName() + ".checkpoint");

        String signature = sign(ledgerHash + "|" + entryCount, hmacKey);

        Checkpoint checkpoint = new Checkpoint(ledgerHash, Instant.now(), entryCount, signature);

        String json = MAPPER.writeValueAsString(checkpoint);
        Files.writeString(checkpointPath, json);
    }

    /**
     * Verifies a checkpoint.
     */
    public static boolean verifyCheckpoint(Path ledgerPath, String hmacKey) {
        Path checkpointPath = ledgerPath.resolveSibling(ledgerPath.getFileName() + ".checkpoint");
        if (!Files.exists(checkpointPath)) {
            return false;
        }

        try {
            String json = Files.readString(checkpointPath);
            Checkpoint checkpoint = MAPPER.readValue(json, Checkpoint.class);

            // Verify signature
            String expectedSig = sign(checkpoint.ledgerHash() + "|" + checkpoint.entryCount(), hmacKey);
            if (!expectedSig.equals(checkpoint.signature())) {
                return false;
            }

            // Verify ledger hash matches current head
            String actualHash = computeLedgerHeadHash(ledgerPath);
            return checkpoint.ledgerHash().equals(actualHash);

        } catch (Exception e) {
            return false;
        }
    }

    static String sign(String data, String hmacKey) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(hmacKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] sig = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sig);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign checkpoint", e);
        }
    }

    private static String computeLedgerHeadHash(Path ledgerPath) throws IOException {
        if (!Files.exists(ledgerPath)) {
            return "0".repeat(64);
        }
        try (BufferedReader reader = Files.newBufferedReader(ledgerPath)) {
            String line;
            String lastLine = null;
            while ((line = reader.readLine()) != null) {
                lastLine = line;
            }
            if (lastLine == null) {
                return "0".repeat(64);
            }
            // Parse JSON properly using ObjectMapper
            try {
                AuditEntry entry = MAPPER.readValue(lastLine, AuditEntry.class);
                return entry.hash();
            } catch (Exception e) {
                // Fallback to string extraction for backward compatibility
                int hashStart = lastLine.lastIndexOf("\"hash\":\"");
                if (hashStart == -1) {
                    return "0".repeat(64);
                }
                hashStart += 8;
                int hashEnd = lastLine.indexOf('"', hashStart);
                return lastLine.substring(hashStart, hashEnd);
            }
        }
    }
}