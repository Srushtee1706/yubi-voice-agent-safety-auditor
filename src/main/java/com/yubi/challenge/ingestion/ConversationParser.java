package com.yubi.challenge.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.networknt.schema.ValidationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/**
 * Streaming JSONL parser for conversation transcripts.
 * Processes one line at a time to handle large files without loading all into memory.
 */
public class ConversationParser {

    private static final Logger log = LoggerFactory.getLogger(ConversationParser.class);

    private final ObjectMapper objectMapper;
    private final SchemaValidator schemaValidator;
    private final boolean validateSchema;
    private final int maxTurnsPerCall;
    private final long maxConversationSizeBytes;

    private final Map<String, Integer> turnCounts = new HashMap<>();
    private final Map<String, Long> conversationSizes = new HashMap<>();

    public ConversationParser(SchemaValidator schemaValidator, boolean validateSchema,
                              int maxTurnsPerCall, long maxConversationSizeBytes) {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.schemaValidator = schemaValidator;
        this.validateSchema = validateSchema;
        this.maxTurnsPerCall = maxTurnsPerCall;
        this.maxConversationSizeBytes = maxConversationSizeBytes;
    }

    /**
     * Parses a JSONL input stream, yielding valid turns via consumer.
     * Invalid lines are logged and skipped.
     *
     * @param inputStream JSONL input stream
     * @param consumer consumer for valid turns
     * @return parsing statistics
     */
    public ParseResult parse(InputStream inputStream, Consumer<ConversationTurn> consumer) throws IngestionException {
        ParseResult.Builder result = ParseResult.builder();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {

            String line;
            int lineNumber = 0;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                result.totalLines++;

                if (line.isBlank()) {
                    continue;
                }

                // Track conversation size for limits
                long lineBytes = line.getBytes(StandardCharsets.UTF_8).length;

                try {
                    JsonNode node = objectMapper.readTree(line);

                    // Schema validation
                    if (validateSchema && schemaValidator != null) {
                        Set<String> errors = schemaValidator.validateWithMessages(node);
                        if (!errors.isEmpty()) {
                            result.invalidLines++;
                            log.debug("Schema validation failed at line {}: {}", lineNumber, errors);
                            continue;
                        }
                    }

                    ConversationTurn turn = objectMapper.treeToValue(node, ConversationTurn.class);

                    // Additional semantic validation
                    if (!turn.isValid()) {
                        result.invalidLines++;
                        log.debug("Invalid turn data at line {}: missing required fields", lineNumber);
                        continue;
                    }

                    // Check limits
                    String callId = turn.callId();
                    int currentTurns = turnCounts.getOrDefault(callId, 0);
                    if (currentTurns >= maxTurnsPerCall) {
                        result.limitExceeded++;
                        log.warn("Max turns per call exceeded for callId={}, skipping turn", callId);
                        continue;
                    }

                    long currentSize = conversationSizes.getOrDefault(callId, 0L);
                    if (currentSize + lineBytes > maxConversationSizeBytes) {
                        result.limitExceeded++;
                        log.warn("Max conversation size exceeded for callId={}, skipping turn", callId);
                        continue;
                    }

                    // Update counters
                    turnCounts.put(callId, currentTurns + 1);
                    conversationSizes.put(callId, currentSize + lineBytes);

                    consumer.accept(turn);
                    result.validTurns++;

                } catch (Exception e) {
                    result.invalidLines++;
                    log.debug("Failed to parse line {}: {}", lineNumber, e.getMessage());
                }
            }

        } catch (IOException e) {
            log.error("IO error during parsing", e);
            throw new IngestionException("IO error during parsing", null, -1, "IO_ERROR", e);
        }

        return result.build();
    }

    /**
     * Parses a single JSONL line.
     */
    public Optional<ConversationTurn> parseLine(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }

        try {
            JsonNode node = objectMapper.readTree(line);

            if (validateSchema && schemaValidator != null) {
                Set<String> errors = schemaValidator.validateWithMessages(node);
                if (!errors.isEmpty()) {
                    return Optional.empty();
                }
            }

            ConversationTurn turn = objectMapper.treeToValue(node, ConversationTurn.class);
            return turn.isValid() ? Optional.of(turn) : Optional.empty();

        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * Parsing statistics.
     */
    public static class ParseResult {
        public final int totalLines;
        public final int validTurns;
        public final int invalidLines;
        public final int limitExceeded;

        private ParseResult(int totalLines, int validTurns, int invalidLines, int limitExceeded) {
            this.totalLines = totalLines;
            this.validTurns = validTurns;
            this.invalidLines = invalidLines;
            this.limitExceeded = limitExceeded;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private int totalLines = 0;
            private int validTurns = 0;
            private int invalidLines = 0;
            private int limitExceeded = 0;

            public Builder totalLines(int v) { totalLines = v; return this; }
            public Builder validTurns(int v) { validTurns = v; return this; }
            public Builder invalidLines(int v) { invalidLines = v; return this; }
            public Builder limitExceeded(int v) { limitExceeded = v; return this; }

            public ParseResult build() {
                return new ParseResult(totalLines, validTurns, invalidLines, limitExceeded);
            }
        }

        @Override
        public String toString() {
            return "ParseResult{totalLines=%d, validTurns=%d, invalidLines=%d, limitExceeded=%d}"
                .formatted(totalLines, validTurns, invalidLines, limitExceeded);
        }
    }
}