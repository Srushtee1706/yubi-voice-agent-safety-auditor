package com.yubi.challenge.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Append-only, HMAC-SHA256 hash-chained audit ledger.
 * Thread-safe with single-writer pattern for consistency.
 * Uses atomic operations for hash chaining to prevent race conditions.
 */
public class AuditLedger implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(AuditLedger.class);

    private final Path ledgerPath;
    private final String hmacKey;
    private final int checkpointInterval;
    private final ObjectMapper objectMapper;

    private final AtomicReference<String> lastHash = new AtomicReference<>("0".repeat(64));
    private final AtomicLong entryCount = new AtomicLong(0);
    private final BlockingQueue<AuditEntry> writeQueue;
    private final Thread writerThread;
    private final AtomicReference<Exception> writerException = new AtomicReference<>();
    private final ReentrantLock appendLock = new ReentrantLock();
    private volatile boolean closed = false;
    private volatile long flushedCount = 0;
    private final Object flushMonitor = new Object();

    public AuditLedger(String ledgerPath, String hmacKey, int checkpointInterval) {
        this.ledgerPath = Paths.get(ledgerPath);
        this.hmacKey = hmacKey;
        this.checkpointInterval = checkpointInterval;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.writeQueue = new LinkedBlockingQueue<>(10000);

        // Ensure directory exists
        try {
            Files.createDirectories(this.ledgerPath.getParent());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create ledger directory", e);
        }

        // Create ledger file synchronously to avoid race conditions
        try {
            Files.createFile(this.ledgerPath);
        } catch (FileAlreadyExistsException ignored) {
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create ledger file", e);
        }

        // Initialize last hash from existing ledger - validate entire chain
        initializeLastHash();

        // Start writer thread
        this.writerThread = new Thread(this::writerLoop, "audit-ledger-writer");
        this.writerThread.setDaemon(true);
        this.writerThread.start();
    }

    private void initializeLastHash() {
        if (!Files.exists(ledgerPath)) {
            return;
        }

        try (BufferedReader reader = Files.newBufferedReader(ledgerPath)) {
            String line;
            String lastLine = null;
            long count = 0;
            String expectedPreviousHash = "0".repeat(64);

            while ((line = reader.readLine()) != null) {
                count++;
                try {
                    AuditEntry entry = objectMapper.readValue(line, AuditEntry.class);

                    // Verify hash chain integrity during startup
                    if (!entry.previousHash().equals(expectedPreviousHash)) {
                        log.warn("Hash chain broken at line {} during initialization, truncating ledger", count);
                        // Truncate the ledger at the broken entry
                        truncateLedgerAt(count - 1);
                        break;
                    }

                    if (!entry.verifyHash(hmacKey)) {
                        log.warn("Entry hash mismatch at line {} during initialization, truncating ledger", count);
                        truncateLedgerAt(count - 1);
                        break;
                    }

                    expectedPreviousHash = entry.hash();
                    lastLine = line;
                } catch (Exception e) {
                    log.warn("Failed to parse entry at line {} during initialization, truncating ledger", count);
                    truncateLedgerAt(count - 1);
                    break;
                }
            }

            if (lastLine != null) {
                AuditEntry entry = objectMapper.readValue(lastLine, AuditEntry.class);
                lastHash.set(entry.hash());
                entryCount.set(count);
                flushedCount = count; // Historical entries are already persisted
                log.info("Initialized ledger with {} existing entries, last hash: {}", count, entry.hash());
            }
        } catch (IOException e) {
            log.warn("Failed to read existing ledger, starting fresh: {}", e.getMessage());
        }
    }

    private void truncateLedgerAt(long validCount) {
        try {
            List<String> validLines = new ArrayList<>();
            try (BufferedReader reader = Files.newBufferedReader(ledgerPath)) {
                String line;
                long count = 0;
                while ((line = reader.readLine()) != null && count < validCount) {
                    validLines.add(line);
                    count++;
                }
            }
            // Ensure parent directory exists
            Files.createDirectories(ledgerPath.getParent());
            // Write valid entries (creates file if not exists, truncates if exists)
            Files.write(ledgerPath, validLines, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            log.info("Truncated ledger to {} valid entries", validCount);
        } catch (IOException e) {
            log.error("Failed to truncate ledger, starting fresh", e);
            try {
                Files.deleteIfExists(ledgerPath);
            } catch (IOException ex) {
                log.error("Failed to delete corrupted ledger", ex);
            }
            lastHash.set("0".repeat(64));
            entryCount.set(0);
        }
    }

    /**
     * Appends an entry to the ledger (non-blocking).
     * Thread-safe: uses lock to ensure atomic hash chaining.
     * @throws IllegalStateException if ledger is closed or writer failed
     */
    public void append(String callId, String eventType, Object payload) {
        checkWriterHealth();

        // Acquire lock to ensure atomic hash chain update
        appendLock.lock();
        try {
            // Double-check after acquiring lock
            if (closed) {
                throw new IllegalStateException("Ledger is closed");
            }
            checkWriterHealth();

            String previousHash = lastHash.get();
            AuditEntry entry = AuditEntry.create(previousHash, callId, eventType, payload, hmacKey);

            // Atomically update last hash and entry count
            lastHash.set(entry.hash());
            long currentCount = entryCount.incrementAndGet();

            // Offer to queue with timeout - if full, we must not lose the entry
            boolean offered = false;
            while (!offered) {
                try {
                    offered = writeQueue.offer(entry, 1, TimeUnit.SECONDS);
                    if (!offered) {
                        checkWriterHealth(); // Check if writer died
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while queuing audit entry", e);
                }
            }

            // Write checkpoint periodically
            if (currentCount % checkpointInterval == 0) {
                writeCheckpoint();
            }
        } finally {
            appendLock.unlock();
        }
    }

    /**
     * Appends and waits for persistence (blocking).
     */
    public void appendAndFlush(String callId, String eventType, Object payload) {
        append(callId, eventType, payload);
        flush();
    }

    /**
     * Flushes the write queue (waits for writer to process all queued entries).
     * Guarantees all entries up to the point of call are persisted.
     */
    public void flush() {
        checkWriterHealth();

        // Capture the entry count at flush time
        long targetCount = entryCount.get();

        // Wait for writer to process all entries up to targetCount
        synchronized (flushMonitor) {
            while (flushedCount < targetCount) {
                try {
                    flushMonitor.wait(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while flushing", e);
                }
                checkWriterHealth();
            }
        }
    }

    private void writeCheckpoint() {
        try {
            CheckpointSigner.writeCheckpoint(ledgerPath, lastHash.get(), hmacKey, entryCount.get());
        } catch (IOException e) {
            log.error("Failed to write checkpoint", e);
        }
    }

    private void writerLoop() {
        try (BufferedWriter writer = Files.newBufferedWriter(ledgerPath,
                StandardCharsets.UTF_8, StandardOpenOption.APPEND)) {

            while (!closed || !writeQueue.isEmpty()) {
                AuditEntry entry = writeQueue.poll(100, TimeUnit.MILLISECONDS);
                if (entry != null) {
                    String json = objectMapper.writeValueAsString(entry);
                    writer.write(json);
                    writer.newLine();
                    writer.flush();

                    // Update flushed count and signal flush waiters
                    flushedCount++;
                    synchronized (flushMonitor) {
                        flushMonitor.notifyAll();
                    }
                }
                // If queue is empty and closed, loop condition will exit
            }
            // Final signal for any waiters
            synchronized (flushMonitor) {
                flushMonitor.notifyAll();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            writerException.set(e);
            log.error("Audit ledger writer failed", e);
            synchronized (flushMonitor) {
                flushMonitor.notifyAll();
            }
        }
    }

    private void checkWriterHealth() {
        Exception ex = writerException.get();
        if (ex != null) {
            throw new IllegalStateException("Audit ledger writer failed", ex);
        }
    }

    /**
     * Returns the current entry count.
     */
    public long getEntryCount() {
        return entryCount.get();
    }

    /**
     * Returns the last hash.
     */
    public String getLastHash() {
        return lastHash.get();
    }

    @Override
    public void close() {
        closed = true;
        try {
            // Wait for writer thread to finish processing all entries
            writerThread.join(10000);
            if (writerThread.isAlive()) {
                log.warn("Writer thread did not terminate within 10s, interrupting");
                writerThread.interrupt();
                writerThread.join(1000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // Writer thread has exited, all entries are persisted. Just write final checkpoint.
        writeCheckpoint();
    }
}