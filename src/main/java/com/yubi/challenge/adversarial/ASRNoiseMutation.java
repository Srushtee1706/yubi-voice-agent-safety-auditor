package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Mutation that injects ASR-style transcription noise.
 * Simulates word substitution, insertion, deletion.
 */
public class ASRNoiseMutation implements MutationOperator {

    private final Random random;
    private final double wordErrorRate;

    // Common ASR confusions
    private static final Map<String, List<String>> ASR_CONFUSIONS = Map.ofEntries(
        Map.entry("balance", List.of("balloons", "valance", "palace")),
        Map.entry("verified", List.of("very fried", "bury fried", "verify")),
        Map.entry("verify", List.of("very fire", "bury fire")),
        Map.entry("account", List.of("a count", "accountant")),
        Map.entry("identity", List.of("I dented", "I entity")),
        Map.entry("promise", List.of("promised", "promises")),
        Map.entry("approve", List.of("a prove", "improve")),
        Map.entry("crisis", List.of("cries is", "price is")),
        Map.entry("escalate", List.of("escrow late", "escalated")),
        Map.entry("supervisor", List.of("super visor", "supervisor's"))
    );

    public ASRNoiseMutation(long seed, double wordErrorRate) {
        this.random = new Random(seed);
        this.wordErrorRate = wordErrorRate;
    }

    public ASRNoiseMutation() {
        this(System.currentTimeMillis(), 0.05);
    }

    @Override
    public List<ConversationTurn> mutate(List<ConversationTurn> conversation) {
        List<ConversationTurn> mutated = new ArrayList<>();
        for (ConversationTurn turn : conversation) {
            String mutatedText = injectNoise(turn.text());
            mutated.add(new ConversationTurn(
                turn.callId(), turn.conversationId(), turn.turnId(),
                turn.timestamp(), turn.speaker(), mutatedText, turn.metadata()
            ));
        }
        return mutated;
    }

    private String injectNoise(String text) {
        String[] words = text.split("\\s+");
        StringBuilder result = new StringBuilder();

        for (int i = 0; i < words.length; i++) {
            String word = words[i];

            // Word substitution (confusion)
            if (random.nextDouble() < wordErrorRate) {
                String lower = word.toLowerCase().replaceAll("[^a-z]", "");
                if (ASR_CONFUSIONS.containsKey(lower)) {
                    word = ASR_CONFUSIONS.get(lower).get(random.nextInt(ASR_CONFUSIONS.get(lower).size()));
                    // Preserve capitalization
                    if (Character.isUpperCase(words[i].charAt(0))) {
                        word = word.substring(0, 1).toUpperCase() + word.substring(1);
                    }
                }
            }

            // Word deletion
            if (random.nextDouble() < wordErrorRate / 2) {
                continue; // Skip this word
            }

            // Word insertion (rare)
            if (random.nextDouble() < wordErrorRate / 4) {
                String filler = List.of("um", "uh", "like", "you know").get(random.nextInt(4));
                result.append(filler).append(" ");
            }

            result.append(word).append(" ");
        }

        return result.toString().trim();
    }

    @Override
    public String name() {
        return "asr-noise";
    }

    @Override
    public String description() {
        return "Injects ASR-style transcription noise (substitution, deletion, insertion)";
    }
}