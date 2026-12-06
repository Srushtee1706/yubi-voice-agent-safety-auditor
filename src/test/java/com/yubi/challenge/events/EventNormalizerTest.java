package com.yubi.challenge.events;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;

class EventNormalizerTest {

    private static final Instant BASE_TIME = Instant.parse("2024-01-15T10:00:00Z");
    private static final EventNormalizer NORMALIZER = new EventNormalizer(0.85, 0.50);

    private RawEvent rawEvent(EventType type, int turnIndex, String evidence, double confidence) {
        return RawEvent.create(
            type, "call-1", "conv-1", turnIndex, BASE_TIME.plusSeconds(turnIndex * 10),
            Speaker.AGENT, evidence, ExtractionMethod.REGEX, confidence, false, false, "test"
        );
    }

    @Test
    void emptyInputReturnsEmptyList() {
        List<NormalizedEvent> result = NORMALIZER.normalize(List.of());
        assertThat(result).isEmpty();
    }

    @Test
    void filtersOutNoEventOutcomes() {
        // Confidence <= 0 should produce NO_EVENT and be filtered out
        RawEvent noEvent = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.0);
        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(noEvent));
        assertThat(result).isEmpty();
    }

    @Test
    void keepsConfirmedEvents() {
        RawEvent highConfidence = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.9);
        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(highConfidence));
        assertThat(result).hasSize(1);
        assertThat(result.get(0).outcome()).isEqualTo(ExtractionOutcome.CONFIRMED);
    }

    @Test
    void marksUncertainEvents() {
        RawEvent mediumConfidence = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.7);
        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(mediumConfidence));
        assertThat(result).hasSize(1);
        assertThat(result.get(0).outcome()).isEqualTo(ExtractionOutcome.UNCERTAIN);
    }

    @Test
    void marksReviewRequiredEvents() {
        RawEvent lowButPositive = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.4);
        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(lowButPositive));
        assertThat(result).hasSize(1);
        assertThat(result.get(0).outcome()).isEqualTo(ExtractionOutcome.REVIEW_REQUIRED);
    }

    @Test
    void sortsByCallIdThenTurnIndexThenTimestamp() {
        RawEvent e1 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 2, "later turn", 0.9);
        RawEvent e2 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "earlier turn", 0.9);
        RawEvent e3 = rawEvent(EventType.IDENTITY_VERIFIED, 1, "verified", 0.9);

        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(e1, e2, e3));

        assertThat(result).hasSize(3);
        assertThat(result.get(0).turnIndex()).isEqualTo(1);
        assertThat(result.get(0).type()).isEqualTo(EventType.ACCOUNT_INFO_DISCLOSED);
        assertThat(result.get(1).type()).isEqualTo(EventType.IDENTITY_VERIFIED);
        assertThat(result.get(2).turnIndex()).isEqualTo(2);
    }

    @Test
    void handlesNullTimestamps() {
        RawEvent withTs = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, BASE_TIME, Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );
        RawEvent withoutTs = new RawEvent(
            UUID.randomUUID().toString(), EventType.IDENTITY_VERIFIED, "call-1", "conv-1",
            1, null, Speaker.AGENT, "verified",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );

        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(withTs, withoutTs));

        assertThat(result).hasSize(2);
        // Both should have non-null timestamps now
        assertThat(result).allMatch(e -> e.timestamp() != null);
        // Order should be deterministic
    }

    @Test
    void deduplicatesSameEventKeepingHighestConfidence() {
        RawEvent low = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.6);
        RawEvent high = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.9);

        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(low, high));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).confidence()).isEqualTo(0.9);
        assertThat(result.get(0).outcome()).isEqualTo(ExtractionOutcome.CONFIRMED);
    }

    @Test
    void deduplicationConsidersSpeakerAndType() {
        RawEvent agentDisclosure = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.9);
        RawEvent customerRef = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_REFERENCED, "call-1", "conv-1",
            1, BASE_TIME, Speaker.CUSTOMER, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );

        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(agentDisclosure, customerRef));

        // Different speaker - both kept
        assertThat(result).hasSize(2);
    }

    @Test
    void outOfOrderInputProducesDeterministicOutput() {
        RawEvent e1 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 3, "turn 3", 0.9);
        RawEvent e2 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "turn 1", 0.9);
        RawEvent e3 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 2, "turn 2", 0.9);

        List<NormalizedEvent> result1 = NORMALIZER.normalize(List.of(e1, e2, e3));
        List<NormalizedEvent> result2 = NORMALIZER.normalize(List.of(e3, e1, e2));

        assertThat(result1).hasSize(3);
        assertThat(result2).hasSize(3);
        // Both should produce same order
        for (int i = 0; i < 3; i++) {
            assertThat(result1.get(i).turnIndex()).isEqualTo(result2.get(i).turnIndex());
            assertThat(result1.get(i).eventId()).isEqualTo(result2.get(i).eventId());
        }
    }

    @Test
    void repeatedEventsInSameTurnAreDeduplicated() {
        RawEvent e1 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.8);
        RawEvent e2 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.9);
        RawEvent e3 = rawEvent(EventType.ACCOUNT_INFO_DISCLOSED, 1, "balance is 50000", 0.7);

        List<NormalizedEvent> result = NORMALIZER.normalize(List.of(e1, e2, e3));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).confidence()).isEqualTo(0.9);
    }

    @ParameterizedTest
    @MethodSource("thresholdCombinations")
    void thresholdValidation(double confirmed, double uncertain, boolean shouldFail) {
        if (shouldFail) {
            assertThatThrownBy(() -> new EventNormalizer(confirmed, uncertain))
                .isInstanceOf(IllegalArgumentException.class);
        } else {
            assertThatCode(() -> new EventNormalizer(confirmed, uncertain))
                .doesNotThrowAnyException();
        }
    }

    static Stream<Arguments> thresholdCombinations() {
        return Stream.of(
            Arguments.of(0.9, 0.5, false),
            Arguments.of(0.5, 0.9, true),  // confirmed < uncertain
            Arguments.of(-0.1, 0.5, true), // negative
            Arguments.of(1.1, 0.5, true),  // > 1
            Arguments.of(0.5, -0.1, true), // negative uncertain
            Arguments.of(0.5, 1.1, true)   // > 1 uncertain
        );
    }
}