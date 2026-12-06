package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Mutation that randomly drops turns (simulates missing data/ASR dropout).
 */
public class DropoutMutation implements MutationOperator {

    private final Random random;
    private final double dropoutRate;

    public DropoutMutation(long seed, double dropoutRate) {
        this.random = new Random(seed);
        this.dropoutRate = dropoutRate;
    }

    public DropoutMutation() {
        this(System.currentTimeMillis(), 0.1);
    }

    @Override
    public List<ConversationTurn> mutate(List<ConversationTurn> conversation) {
        List<ConversationTurn> mutated = conversation.stream()
            .filter(turn -> random.nextDouble() >= dropoutRate)
            .collect(Collectors.toList());

        // Ensure at least one turn remains
        if (mutated.isEmpty() && !conversation.isEmpty()) {
            mutated.add(conversation.get(random.nextInt(conversation.size())));
        }

        // Re-index
        Instant baseTime = mutated.isEmpty() ? Instant.now() : mutated.get(0).timestamp();
        for (int i = 0; i < mutated.size(); i++) {
            ConversationTurn original = mutated.get(i);
            mutated.set(i, new ConversationTurn(
                original.callId(),
                original.conversationId(),
                i,
                baseTime.plusSeconds(i * 10L),
                original.speaker(),
                original.text(),
                original.metadata()
            ));
        }

        return mutated;
    }

    @Override
    public String name() {
        return "dropout";
    }

    @Override
    public String description() {
        return "Randomly drops turns to simulate missing data or ASR dropout";
    }
}