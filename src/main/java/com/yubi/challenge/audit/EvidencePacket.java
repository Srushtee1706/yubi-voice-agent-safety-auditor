package com.yubi.challenge.audit;

import com.yubi.challenge.events.NormalizedEvent;
import com.yubi.challenge.verification.VerificationResult;

import java.time.Instant;
import java.util.List;

/**
 * Structured evidence packet for a detected violation.
 * Contains all information needed for human review or automated remediation.
 */
public record EvidencePacket(
    String packetId,
    String callId,
    String conversationId,
    String invariantId,
    String invariantName,
    VerificationResult.Outcome outcome,
    List<NormalizedEvent> evidenceEvents,
    String explanation,
    Instant timestamp,
    boolean reviewRequired,
    String ledgerEntryHash
) {
    public static EvidencePacket fromVerificationResult(
        String callId,
        String conversationId,
        VerificationResult result,
        String ledgerEntryHash
    ) {
        return new EvidencePacket(
            java.util.UUID.randomUUID().toString(),
            callId,
            conversationId,
            result.invariantId(),
            result.invariantName(),
            result.outcome(),
            result.evidenceEvents(),
            result.explanation(),
            result.timestamp(),
            result.reviewRequired(),
            ledgerEntryHash
        );
    }

    /**
     * Returns a human-readable summary.
     */
    public String summarize() {
        return String.format(
            "EvidencePacket[%s]: %s (%s) - call=%s, events=%d, review=%s",
            invariantId, invariantName, outcome, callId, evidenceEvents.size(), reviewRequired
        );
    }
}