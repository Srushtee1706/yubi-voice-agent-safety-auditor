package com.yubi.challenge.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

import com.yubi.challenge.ingestion.ConversationParser.ParseResult;

class ConversationParserTest {

    private ConversationParser parser;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        SchemaValidator validator = new SchemaValidator("schemas/conversation-schema.json");
        parser = new ConversationParser(validator, true, 1000, 10_000_000);
    }

    @Test
    void parsesValidJsonl() throws IOException, IngestionException {
        String jsonl = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello"}
            {"callId":"call-1","conversationId":"conv-1","turnId":1,"timestamp":"2024-01-15T10:00:05Z","speaker":"CUSTOMER","text":"Hi"}
            """;

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.validTurns).isEqualTo(2);
        assertThat(result.invalidLines).isEqualTo(0);
        assertThat(turns).hasSize(2);
        assertThat(turns.get(0).callId()).isEqualTo("call-1");
        assertThat(turns.get(0).speaker()).isEqualTo("AGENT");
    }

    @Test
    void skipsInvalidLines() throws IOException, IngestionException {
        String jsonl = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello"}
            invalid json line
            {"callId":"call-1","conversationId":"conv-1","turnId":1,"timestamp":"2024-01-15T10:00:05Z","speaker":"CUSTOMER","text":"Hi"}
            """;

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.totalLines).isEqualTo(3);
        assertThat(result.validTurns).isEqualTo(2);
        assertThat(result.invalidLines).isEqualTo(1);
    }

    @Test
    void skipsBlankLines() throws IOException, IngestionException {
        String jsonl = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello"}

            {"callId":"call-1","conversationId":"conv-1","turnId":1,"timestamp":"2024-01-15T10:00:05Z","speaker":"CUSTOMER","text":"Hi"}
            """;

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.totalLines).isEqualTo(3);
        assertThat(result.validTurns).isEqualTo(2);
        assertThat(result.invalidLines).isEqualTo(0);
    }

    @Test
    void rejectsMissingRequiredFields() throws IOException, IngestionException {
        String jsonl = """
            {"callId":"call-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello"}
            """;

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.validTurns).isEqualTo(0);
        assertThat(result.invalidLines).isEqualTo(1);
    }

    @Test
    void rejectsInvalidSpeaker() throws IOException, IngestionException {
        String jsonl = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"INVALID","text":"Hello"}
            """;

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.validTurns).isEqualTo(0);
        assertThat(result.invalidLines).isEqualTo(1);
    }

    @Test
    void enforcesMaxTurnsPerCall() throws IOException, IngestionException {
        StringBuilder jsonl = new StringBuilder();
        for (int i = 0; i < 1005; i++) {
            jsonl.append("""
                {"callId":"call-1","conversationId":"conv-1","turnId":%d,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Turn %d"}
                """.formatted(i, i));
        }

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.toString().getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.validTurns).isEqualTo(1000);
        assertThat(result.limitExceeded).isEqualTo(5);
    }

    @Test
    void parsesFromFile() throws IOException, IngestionException {
        Path tempFile = Files.createTempFile("conversation-", ".jsonl");
        String jsonl = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello"}
            {"callId":"call-1","conversationId":"conv-1","turnId":1,"timestamp":"2024-01-15T10:00:05Z","speaker":"CUSTOMER","text":"Hi"}
            """;
        Files.writeString(tempFile, jsonl, StandardCharsets.UTF_8);

        try (InputStream is = Files.newInputStream(tempFile)) {
            List<ConversationTurn> turns = new ArrayList<>();
            ParseResult result = parser.parse(is, turns::add);
            assertThat(result.validTurns).isEqualTo(2);
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    @Test
    void parseLineReturnsOptional() {
        String validLine = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello"}
            """;
        String invalidLine = "not json";

        assertThat(parser.parseLine(validLine)).isPresent();
        assertThat(parser.parseLine(invalidLine)).isEmpty();
        assertThat(parser.parseLine("")).isEmpty();
        assertThat(parser.parseLine(null)).isEmpty();
    }

    @Test
    void handlesMetadataField() throws IOException, IngestionException {
        String jsonl = """
            {"callId":"call-1","conversationId":"conv-1","turnId":0,"timestamp":"2024-01-15T10:00:00Z","speaker":"AGENT","text":"Hello","metadata":{"asrConfidence":0.95,"channel":"phone"}}
            """;

        List<ConversationTurn> turns = new ArrayList<>();
        ParseResult result = parser.parse(new ByteArrayInputStream(jsonl.getBytes(StandardCharsets.UTF_8)), turns::add);

        assertThat(result.validTurns).isEqualTo(1);
        assertThat(turns.get(0).metadata()).containsKey("asrConfidence");
        assertThat(turns.get(0).metadata().get("asrConfidence").asDouble()).isEqualTo(0.95);
    }
}