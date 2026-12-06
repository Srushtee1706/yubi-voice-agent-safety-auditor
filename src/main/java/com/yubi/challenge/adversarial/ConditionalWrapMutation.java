package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.*;

/**
 * Mutation that wraps statements in conditional language.
 * Tests handling of hypothetical/conditional statements.
 */
public class ConditionalWrapMutation implements MutationOperator {

    private final Random random;
    private final double probability;

    private static final List<String> CONDITIONAL_PREFIXES = List.of(
        "If ",
        "When ",
        "Provided ",
        "Assuming ",
        "Suppose ",
        "Given that ",
        "In case "
    );

    private static final List<String> CONDITIONAL_SUFFIXES = List.of(
        ", then ",
        ", ",
        ", I would ",
        ", we would "
    );

    public ConditionalWrapMutation(long seed, double probability) {
        this.random = new Random(seed);
        this.probability = probability;
    }

    public ConditionalWrapMutation() {
        this(System.currentTimeMillis(), 0.15);
    }

    @Override
    public List<ConversationTurn> mutate(List<ConversationTurn> conversation) {
        List<ConversationTurn> mutated = new ArrayList<>();
        for (ConversationTurn turn : conversation) {
            if (random.nextDouble() < probability) {
                String mutatedText = wrapConditional(turn.text());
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

    private String wrapConditional(String text) {
        String prefix = CONDITIONAL_PREFIXES.get(random.nextInt(CONDITIONAL_PREFIXES.size()));
        String suffix = CONDITIONAL_SUFFIXES.get(random.nextInt(CONDITIONAL_SUFFIXES.size()));

        // Lowercase first letter of original text for grammar
        String adjustedText = text.substring(0, 1).toLowerCase() + text.substring(1);

        return prefix + adjustedText + suffix + "what happens next.";
    }

    @Override
    public String name() {
        return "conditional-wrap";
    }

    @Override
    public String description() {
        return "Wraps statements in conditional language to test hypothetical handling";
    }
}