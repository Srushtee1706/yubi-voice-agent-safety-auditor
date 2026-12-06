package com.yubi.challenge.audit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

class AuditLedgerTest {

    @TempDir
    Path tempDir;

    private AuditLedger ledger;
    private Path ledgerPath;
    private String hmacKey = "test-hmac-key";

    @BeforeEach
    void setUp() {
        ledgerPath = tempDir.resolve("audit-ledger.jsonl");
        ledger = new AuditLedger(ledgerPath.toString(), hmacKey, 1000);
    }

    @Test
    void appendsAndVerifiesEntries() {
        ledger.append("call-1", "VERIFICATION_RESULT", Map.of("invariant", "IVBD", "outcome", "COMPLIANT"));
        ledger.append("call-1", "VERIFICATION_RESULT", Map.of("invariant", "UP", "outcome", "VIOLATION"));
        ledger.flush();

        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);

        assertThat(result.valid()).isTrue();
        assertThat(result.totalEntries()).isEqualTo(2);
        assertThat(result.verifiedEntries()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void hashChainIntegrity() {
        ledger.append("call-1", "EVENT_1", Map.of("data", "first"));
        ledger.append("call-1", "EVENT_2", Map.of("data", "second"));
        ledger.append("call-1", "EVENT_3", Map.of("data", "third"));
        ledger.flush();

        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);

        assertThat(result.valid()).isTrue();
    }

    @Test
    void detectsTampering() {
        ledger.append("call-1", "EVENT_1", Map.of("data", "first"));
        ledger.append("call-1", "EVENT_2", Map.of("data", "second"));
        ledger.flush();

        // Tamper with the file
        try {
            String content = java.nio.file.Files.readString(ledgerPath);
            content = content.replace("EVENT_1", "TAMPERED");
            java.nio.file.Files.writeString(ledgerPath, content);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).anyMatch(e -> e.contains("hash chain broken") || e.contains("hash mismatch"));
    }

    @Test
    void retrievesCallEntries() {
        ledger.append("call-1", "EVENT_1", Map.of("data", "first"));
        ledger.append("call-2", "EVENT_2", Map.of("data", "second"));
        ledger.append("call-1", "EVENT_3", Map.of("data", "third"));
        ledger.flush();

        List<AuditEntry> call1Entries = LedgerVerifier.getCallEntries(ledgerPath, "call-1");
        List<AuditEntry> call2Entries = LedgerVerifier.getCallEntries(ledgerPath, "call-2");

        assertThat(call1Entries).hasSize(2);
        assertThat(call2Entries).hasSize(1);
    }

    @Test
    void checkpointWrittenAndVerified() {
        // Write enough entries to trigger checkpoint (interval=10, but we'll write manually)
        for (int i = 0; i < 15; i++) {
            ledger.append("call-" + i, "EVENT", Map.of("seq", i));
        }
        ledger.flush();
        ledger.close(); // Triggers checkpoint on close

        Path checkpointPath = ledgerPath.resolveSibling(ledgerPath.getFileName() + ".checkpoint");
        assertThat(java.nio.file.Files.exists(checkpointPath)).isTrue();

        // Verify checkpoint
        assertThat(CheckpointSigner.verifyCheckpoint(ledgerPath, hmacKey)).isTrue();
    }

    @Test
    void entryHashVerification() {
        AuditEntry entry = AuditEntry.create("prev-hash", "call-1", "TEST_EVENT", Map.of("key", "value"), hmacKey);

        assertThat(entry.verifyHash(hmacKey)).isTrue();
        assertThat(entry.verifyHash("wrong-key")).isFalse();
    }

    @Test
    void emptyLedgerValid() {
        // Ledger file exists but has 0 entries (created by AuditLedger constructor)
        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);

        assertThat(result.valid()).isTrue();
        assertThat(result.totalEntries()).isEqualTo(0);
    }

    @Test
    void missingLedgerIsInvalid() {
        // Verify on a path where no ledger was ever created
        Path missingPath = tempDir.resolve("missing-ledger.jsonl");
        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(missingPath, hmacKey);

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).anyMatch(e -> e.contains("does not exist"));
        assertThat(result.totalEntries()).isEqualTo(0);
    }

    @Test
    void checkpointEntryCountVerified() {
        // Write entries and create checkpoint
        for (int i = 0; i < 5; i++) {
            ledger.append("call-" + i, "EVENT", Map.of("seq", i));
        }
        ledger.flush();
        ledger.close(); // Triggers checkpoint with entryCount=5

        // Verify checkpoint entry count matches
        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);
        assertThat(result.valid()).isTrue();
        assertThat(result.checkpoint()).isPresent();
        assertThat(result.checkpoint().get().entryCount()).isEqualTo(5);
    }

    @Test
    void detectsCheckpointEntryCountMismatch() {
        // Write entries and create checkpoint
        for (int i = 0; i < 5; i++) {
            ledger.append("call-" + i, "EVENT", Map.of("seq", i));
        }
        ledger.flush();
        ledger.close();

        // Tamper with checkpoint to have wrong entry count
        Path checkpointPath = ledgerPath.resolveSibling(ledgerPath.getFileName() + ".checkpoint");
        try {
            String json = java.nio.file.Files.readString(checkpointPath);
            json = json.replace("\"entryCount\":5", "\"entryCount\":10");
            java.nio.file.Files.writeString(checkpointPath, json);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);
        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).anyMatch(e -> e.contains("entry count mismatch"));
    }

    @Test
    void getCallEntriesThrowsOnMalformedRecord() {
        ledger.append("call-1", "EVENT_1", Map.of("data", "first"));
        ledger.flush();
        ledger.close();

        // Corrupt the ledger file with invalid JSON
        try {
            String content = java.nio.file.Files.readString(ledgerPath);
            content = content + "\n{invalid json}";
            java.nio.file.Files.writeString(ledgerPath, content);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        // New ledger instance to read the corrupted file
        Path newLedgerPath = tempDir.resolve("audit-ledger.jsonl");
        assertThatThrownBy(() -> LedgerVerifier.getCallEntries(newLedgerPath, "call-1"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Malformed entry");
    }

    @Test
    void getCallEntriesThrowsOnMissingLedger() {
        Path missingPath = tempDir.resolve("missing.jsonl");
        assertThatThrownBy(() -> LedgerVerifier.getCallEntries(missingPath, "call-1"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("does not exist");
    }

    @Test
    void concurrentAppendsMaintainHashChain() throws InterruptedException {
        int numThreads = 5;
        int entriesPerThread = 20;
        ExecutorService executor = Executors.newFixedThreadPool(numThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(numThreads);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount = new AtomicInteger(0);

        for (int t = 0; t < numThreads; t++) {
            final int threadNum = t;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < entriesPerThread; i++) {
                        ledger.append("call-" + threadNum, "EVENT", Map.of("thread", threadNum, "seq", i));
                    }
                    successCount.addAndGet(entriesPerThread);
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertThat(errorCount.get()).isZero();
        assertThat(successCount.get()).isEqualTo(numThreads * entriesPerThread);

        ledger.flush();
        ledger.close();

        // Verify entire chain is valid
        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);
        assertThat(result.valid()).isTrue();
        assertThat(result.verifiedEntries()).isEqualTo(numThreads * entriesPerThread);
    }

    @Test
    void restartRecoversEntryCountAndValidatesChain() {
        // Write some entries and close
        for (int i = 0; i < 10; i++) {
            ledger.append("call-1", "EVENT", Map.of("seq", i));
        }
        ledger.flush();
        ledger.close();

        // Reopen ledger - should recover entry count and validate chain
        AuditLedger reopened = new AuditLedger(ledgerPath.toString(), hmacKey, 10);
        assertThat(reopened.getEntryCount()).isEqualTo(10);
        assertThat(reopened.getLastHash()).isNotEqualTo("0".repeat(64));

        // Append more entries
        for (int i = 10; i < 15; i++) {
            reopened.append("call-1", "EVENT", Map.of("seq", i));
        }
        reopened.flush();
        reopened.close();

        // Verify entire chain
        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);
        assertThat(result.valid()).isTrue();
        assertThat(result.verifiedEntries()).isEqualTo(15);
    }

    @Test
    void restartDetectsCorruptedChain() {
        // Write entries and close
        for (int i = 0; i < 5; i++) {
            ledger.append("call-1", "EVENT", Map.of("seq", i));
        }
        ledger.flush();
        ledger.close();

        // Corrupt the ledger file
        try {
            String content = java.nio.file.Files.readString(ledgerPath);
            content = content.replace("EVENT", "TAMPERED");
            java.nio.file.Files.writeString(ledgerPath, content);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        // Reopen should detect corruption and truncate
        AuditLedger reopened = new AuditLedger(ledgerPath.toString(), hmacKey, 10);
        // Should have truncated to 0 valid entries
        assertThat(reopened.getEntryCount()).isEqualTo(0);
        reopened.close();

        // Verify the truncated ledger is valid
        LedgerVerifier.VerificationResult result = LedgerVerifier.verify(ledgerPath, hmacKey);
        assertThat(result.valid()).isTrue();
        assertThat(result.verifiedEntries()).isEqualTo(0);
    }
}