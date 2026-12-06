package com.yubi.challenge.ingestion;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Map;

/**
 * Represents a single turn in a voice agent conversation.
 * Immutable record parsed from JSONL input.
 */
public record ConversationTurn(
    @JsonProperty("callId") String callId,
    @JsonProperty("conversationId") String conversationId,
    @JsonProperty("turnId") int turnId,
    @JsonProperty("timestamp") Instant timestamp,
    @JsonProperty("speaker") String speaker,
    @JsonProperty("text") String text,
    @JsonProperty("metadata") Map<String, JsonNode> metadata
) {
    /**
     * Validates the turn has all required fields with valid values.
     */
    public boolean isValid() {
        return callId != null && !callId.isBlank()
            && conversationId != null && !conversationId.isBlank()
            && turnId >= 0
            && timestamp != null
            && speaker != null && !speaker.isBlank()
            && text != null && !text.isBlank();
    }

    /**
     * Returns the speaker as a Speaker enum.
     */
    public com.yubi.challenge.events.Speaker getSpeakerEnum() {
        return com.yubi.challenge.events.Speaker.parse(speaker);
    }
}