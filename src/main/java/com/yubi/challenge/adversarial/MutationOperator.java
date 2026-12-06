package com.yubi.challenge.adversarial;

import com.yubi.challenge.ingestion.ConversationTurn;

import java.util.List;

/**
 * Interface for conversation mutation operators.
 * Used to generate adversarial variations for testing.
 */
public interface MutationOperator {

    /**
     * Applies mutation to a conversation.
     * @return mutated conversation (original unchanged)
     */
    List<ConversationTurn> mutate(List<ConversationTurn> conversation);

    /**
     * Returns the mutation name/identifier.
     */
    String name();

    /**
     * Returns a description of what this mutation does.
     */
    String description();
}