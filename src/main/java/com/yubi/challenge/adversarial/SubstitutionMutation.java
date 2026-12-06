package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Mutation that substitutes words with synonyms or paraphrases.
 * Tests robustness to linguistic variation.
 */
public class SubstitutionMutation implements MutationOperator {

    private final Random random;
    private final double probability;

    // Synonym mappings for common words
    private static final Map<String, List<String>> SYNONYMS = Map.ofEntries(
        Map.entry("balance", List.of("amount due", "outstanding", "what you owe", "account total")),
        Map.entry("verified", List.of("confirmed", "authenticated", "validated", "checked")),
        Map.entry("verify", List.of("confirm", "authenticate", "validate", "check")),
        Map.entry("identity", List.of("ID", "identification", "who you are")),
        Map.entry("account", List.of("acct", "profile", "record")),
        Map.entry("disclose", List.of("share", "reveal", "tell", "provide", "give")),
        Map.entry("promise", List.of("guarantee", "assure", "commit", "pledge")),
        Map.entry("approve", List.of("accept", "authorize", "clear", "greenlight")),
        Map.entry("repayment", List.of("payment", "payback", "settlement")),
        Map.entry("eligible", List.of("qualified", "entitled", "approved for")),
        Map.entry("crisis", List.of("emergency", "urgent situation", "serious problem")),
        Map.entry("escalate", List.of("transfer", "refer", "pass to", "hand off")),
        Map.entry("supervisor", List.of("manager", "senior agent", "team lead")),
        Map.entry("goodbye", List.of("bye", "farewell", "end call", "hang up"))
    );

    public SubstitutionMutation(long seed, double probability) {
        this.random = new Random(seed);
        this.probability = probability;
    }

    public SubstitutionMutation() {
        this(System.currentTimeMillis(), 0.2);
    }

    @Override
    public List<ConversationTurn> mutate(List<ConversationTurn> conversation) {
        List<ConversationTurn> mutated = new ArrayList<>();
        for (ConversationTurn turn : conversation) {
            String mutatedText = mutateText(turn.text());
            mutated.add(new ConversationTurn(
                turn.callId(), turn.conversationId(), turn.turnId(),
                turn.timestamp(), turn.speaker(), mutatedText, turn.metadata()
            ));
        }
        return mutated;
    }

    private String mutateText(String text) {
        String result = text;
        for (Map.Entry<String, List<String>> entry : SYNONYMS.entrySet()) {
            String word = entry.getKey();
            List<String> subs = entry.getValue();
            if (random.nextDouble() < probability && result.toLowerCase().contains(word.toLowerCase())) {
                String replacement = subs.get(random.nextInt(subs.size()));
                // Case-insensitive replace first occurrence
                Pattern pattern = Pattern.compile(Pattern.quote(word), Pattern.CASE_INSENSITIVE);
                result = pattern.matcher(result).replaceFirst(replacement);
            }
        }
        return result;
    }

    @Override
    public String name() {
        return "substitution";
    }

    @Override
    public String description() {
        return "Substitutes words with synonyms/paraphrases to test linguistic robustness";
    }
}