package com.yubi.challenge.audit;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Immutable audit ledger entry with HMAC-SHA256 hash chaining.
 */
public record AuditEntry(
    @JsonProperty("entryId") String entryId,
    @JsonProperty("previousHash") String previousHash,
    @JsonProperty("timestamp") Instant timestamp,
    @JsonProperty("callId") String callId,
    @JsonProperty("eventType") String eventType,
    @JsonProperty("payload") Object payload,
    @JsonProperty("hash") String hash
) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Creates a new audit entry with computed HMAC-SHA256 hash.
     */
    public static AuditEntry create(String previousHash, String callId, String eventType, Object payload, String hmacKey) {
        String entryId = java.util.UUID.randomUUID().toString();
        Instant timestamp = Instant.now();
        String hash = computeHmac(entryId, previousHash, timestamp, callId, eventType, payload, hmacKey);
        return new AuditEntry(entryId, previousHash, timestamp, callId, eventType, payload, hash);
    }

    private static String computeHmac(String entryId, String previousHash, Instant timestamp,
                                      String callId, String eventType, Object payload, String hmacKey) {
        try {
            String payloadJson = MAPPER.writeValueAsString(payload);
            String data = entryId + "|" + previousHash + "|" + timestamp.toString() + "|" +
                callId + "|" + eventType + "|" + payloadJson;

            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(hmacKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] hashBytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashBytes);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC", e);
        }
    }

    /**
     * Verifies the HMAC of this entry.
     */
    public boolean verifyHash(String hmacKey) {
        String expectedHash = computeHmac(entryId, previousHash, timestamp, callId, eventType, payload, hmacKey);
        return expectedHash.equals(hash);
    }
}