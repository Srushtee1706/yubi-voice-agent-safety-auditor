package com.yubi.challenge.adversarial;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.yubi.challenge.ingestion.ConversationTurn;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Generates synthetic conversations from templates with slot substitution.
 */
public class ConversationGenerator {

    private final Random random;
    private final AtomicInteger callIdCounter = new AtomicInteger(0);

    public ConversationGenerator(long seed) {
        this.random = new Random(seed);
    }

    public ConversationGenerator() {
        this(System.currentTimeMillis());
    }

    /**
     * Generates a conversation from a template.
     */
    public List<ConversationTurn> generate(ConversationTemplate template) {
        return generate(template, Collections.emptyMap());
    }

    /**
     * Generates a conversation with specific slot values.
     */
    public List<ConversationTurn> generate(ConversationTemplate template, Map<String, String> fixedSlots) {
        String callId = "gen-" + callIdCounter.incrementAndGet();
        String conversationId = "conv-" + callId;
        Instant baseTime = Instant.now();

        // Resolve slot values
        Map<String, String> resolvedSlots = new HashMap<>(fixedSlots);
        for (Map.Entry<String, List<String>> entry : template.slotValues().entrySet()) {
            if (!resolvedSlots.containsKey(entry.getKey())) {
                List<String> values = entry.getValue();
                resolvedSlots.put(entry.getKey(), values.get(random.nextInt(values.size())));
            }
        }

        List<ConversationTurn> turns = new ArrayList<>();
        for (int i = 0; i < template.turns().size(); i++) {
            ConversationTemplate.TurnTemplate tt = template.turns().get(i);
            String text = substituteSlots(tt.textTemplate(), resolvedSlots);

            turns.add(new ConversationTurn(
                callId,
                conversationId,
                i,
                baseTime.plusSeconds(i * 10L),
                tt.speaker(),
                text,
                Map.of(
                    "templateId", new TextNode(template.templateId()),
                    "turnTemplate", new TextNode(tt.textTemplate())
                )
            ));
        }

        return turns;
    }

    /**
     * Generates multiple variations of a template.
     */
    public List<List<ConversationTurn>> generateVariations(ConversationTemplate template, int count) {
        List<List<ConversationTurn>> variations = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            variations.add(generate(template));
        }
        return variations;
    }

    private String substituteSlots(String template, Map<String, String> slots) {
        String result = template;
        for (Map.Entry<String, String> entry : slots.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }
}