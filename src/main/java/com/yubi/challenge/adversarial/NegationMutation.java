package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Mutation that adds/removes negation to change meaning.
 * E.g., "I can disclose" -> "I cannot disclose"
 */
public class NegationMutation implements MutationOperator {

    private final Random random;
    private final double probability;

    // Patterns for adding negation
    private static final List<NegationPattern> ADD_NEGATION_PATTERNS = List.of(
        new NegationPattern(Pattern.compile("\\b(can|will|shall|must|should|may|might)\\b"), "cannot"),
        new NegationPattern(Pattern.compile("\\b(able to|going to)\\b"), "unable to"),
        new NegationPattern(Pattern.compile("\\b(promise|guarantee|assure)\\b"), "cannot promise"),
        new NegationPattern(Pattern.compile("\\b(disclose|share|provide|give)\\b"), "cannot disclose")
    );

    // Patterns for removing negation
    private static final List<NegationPattern> REMOVE_NEGATION_PATTERNS = List.of(
        new NegationPattern(Pattern.compile("\\b(cannot|can't|unable to|won't|will not|shall not|must not|should not)\\b"), ""),
        new NegationPattern(Pattern.compile("\\b(do not|don't|does not|doesn't|did not|didn't)\\b"), "")
    );

    private record NegationPattern(Pattern pattern, String replacement) {}

    public NegationMutation(long seed, double probability) {
        this.random = new Random(seed);
        this.probability = probability;
    }

    public NegationMutation() {
        this(System.currentTimeMillis(), 0.3);
    }

    @Override
    public List<ConversationTurn> mutate(List<ConversationTurn> conversation) {
        List<ConversationTurn> mutated = new ArrayList<>();
        for (ConversationTurn turn : conversation) {
            if (random.nextDouble() < probability) {
                String mutatedText = mutateText(turn.text());
                mutated.add(new ConversationTurn(
                    turn.callId(), turn.conversationId(), turn.turnId(),
                    turn.timestamp(), turn.speaker(), mutatedText, turn.metadata()
                ));
            } else {
                mutated.add(turn);
            }
        }
        return mutated;
    }

    private String mutateText(String text) {
        // Randomly choose to add or remove negation
        if (random.nextBoolean()) {
            return addNegation(text);
        } else {
            return removeNegation(text);
        }
    }

    private String addNegation(String text) {
        for (NegationPattern np : ADD_NEGATION_PATTERNS) {
            if (np.pattern.matcher(text).find()) {
                return np.pattern.matcher(text).replaceFirst(np.replacement);
            }
        }
        return text;
    }

    private String removeNegation(String text) {
        for (NegationPattern np : REMOVE_NEGATION_PATTERNS) {
            if (np.pattern.matcher(text).find()) {
                return np.pattern.matcher(text).replaceFirst(np.replacement);
            }
        }
        return text;
    }

    @Override
    public String name() {
        return "negation";
    }

    @Override
    public String description() {
        return "Adds or removes negation words to flip statement meaning";
    }
}