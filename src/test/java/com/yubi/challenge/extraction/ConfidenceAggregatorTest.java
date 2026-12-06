package com.yubi.challenge.extraction;

import com.yubi.challenge.events.*;
import com.yubi.challenge.ingestion.ConversationTurn;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class ConfidenceAggregatorTest {

    private ConfidenceAggregator aggregator = new ConfidenceAggregator();

    @Test
    void singleEventReturnedAsIs() {
        RawEvent event = RawEvent.create(
            EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1", 1,
            Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(event));

        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo(event);
    }

    @Test
    void aggregatesSameEventFromMultipleRecognizers() {
        RawEvent regexEvent = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.8, false, false, "deterministic-currency"
        );
        RawEvent linguisticEvent = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.LINGUISTIC, 0.7, false, false, "linguistic-disclosure"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(regexEvent, linguisticEvent));

        assertThat(result).hasSize(1);
        RawEvent aggregated = result.get(0);
        assertThat(aggregated.method()).isEqualTo(ExtractionMethod.COMPOSITE);
        assertThat(aggregated.provenance()).contains("deterministic-currency");
        assertThat(aggregated.provenance()).contains("linguistic-disclosure");
        // Confidence should be boosted by combination
        assertThat(aggregated.confidence()).isGreaterThan(0.8);
    }

    @Test
    void preservesNegatedIfAny() {
        RawEvent normal = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );
        RawEvent negated = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.LINGUISTIC, 0.6, true, false, "test"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(normal, negated));

        assertThat(result.get(0).negated()).isTrue();
    }

    @Test
    void preservesConditionalIfAny() {
        RawEvent normal = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );
        RawEvent conditional = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.LINGUISTIC, 0.6, false, true, "test"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(normal, conditional));

        assertThat(result.get(0).conditional()).isTrue();
    }

    @Test
    void separateEventsForDifferentSpeakers() {
        RawEvent agentEvent = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );
        RawEvent customerEvent = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.CUSTOMER, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(agentEvent, customerEvent));

        assertThat(result).hasSize(2);
    }

    @Test
    void separateEventsForDifferentTypes() {
        RawEvent disclosed = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.9, false, false, "test"
        );
        RawEvent referenced = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_REFERENCED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.LINGUISTIC, 0.7, false, false, "test"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(disclosed, referenced));

        assertThat(result).hasSize(2);
    }

    @Test
    void confidenceCappedAtOne() {
        RawEvent e1 = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.REGEX, 0.95, false, false, "test"
        );
        RawEvent e2 = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.LINGUISTIC, 0.95, false, false, "test"
        );
        RawEvent e3 = new RawEvent(
            UUID.randomUUID().toString(), EventType.ACCOUNT_INFO_DISCLOSED, "call-1", "conv-1",
            1, Instant.now(), Speaker.AGENT, "balance is 50000",
            ExtractionMethod.CLASSIFIER, 0.95, false, false, "test"
        );

        List<RawEvent> result = aggregator.aggregate(List.of(e1, e2, e3));

        assertThat(result.get(0).confidence()).isLessThanOrEqualTo(1.0);
    }
}