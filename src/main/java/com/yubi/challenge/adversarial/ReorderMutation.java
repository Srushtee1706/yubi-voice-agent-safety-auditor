package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Mutation that reorders turns in a conversation.
 * Tests out-of-order event handling.
 */
public class ReorderMutation implements MutationOperator {

    private final Random random;
    private final double probability;

    public ReorderMutation(long seed, double probability) {
        this.random = new Random(seed);
        this.probability = probability;
    }

    public ReorderMutation() {
        this(System.currentTimeMillis(), 0.2);
    }

    @Override
    public List<ConversationTurn> mutate(List<ConversationTurn> conversation) {
        if (conversation.size() < 3 || random.nextDouble() >= probability) {
            return new ArrayList<>(conversation);
        }

        // Strategy: swap two adjacent turns, or move a turn
        List<ConversationTurn> mutated = new ArrayList<>(conversation);
        int strategy = random.nextInt(3);

        switch (strategy) {
            case 0 -> swapAdjacent(mutated);
            case 1 -> moveTurn(mutated);
            case 2 -> shuffleSegment(mutated);
        }

        // Update turnIds and timestamps to match new order
        Instant baseTime = mutated.get(0).timestamp();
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

    private void swapAdjacent(List<ConversationTurn> list) {
        if (list.size() < 2) return;
        int i = random.nextInt(list.size() - 1);
        Collections.swap(list, i, i + 1);
    }

    private void moveTurn(List<ConversationTurn> list) {
        if (list.size() < 3) return;
        int from = random.nextInt(list.size());
        int to = random.nextInt(list.size());
        ConversationTurn turn = list.remove(from);
        list.add(to, turn);
    }

    private void shuffleSegment(List<ConversationTurn> list) {
        if (list.size() < 4) return;
        int start = random.nextInt(list.size() - 2);
        int end = start + 2 + random.nextInt(list.size() - start - 1);
        List<ConversationTurn> segment = new ArrayList<>(list.subList(start, end));
        Collections.shuffle(segment, random);
        for (int i = 0; i < segment.size(); i++) {
            list.set(start + i, segment.get(i));
        }
    }

    @Override
    public String name() {
        return "reorder";
    }

    @Override
    public String description() {
        return "Reorders conversation turns to test out-of-order handling";
    }
}