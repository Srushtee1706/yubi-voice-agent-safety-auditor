package com.yubi.challenge.adversarial;

import java.util.List;
import java.util.Map;

/**
 * Template for generating synthetic conversations.
 * Supports parameterized slots for variation.
 */
public record ConversationTemplate(
    String templateId,
    String description,
    List<TurnTemplate> turns,
    Map<String, List<String>> slotValues
) {

    public record TurnTemplate(
        String speaker,  // "AGENT" or "CUSTOMER"
        String textTemplate,  // Template with {slots}
        Map<String, String> metadata
    ) {}

    /**
     * Creates a compliant conversation template (verification before disclosure).
     */
    public static ConversationTemplate compliantTemplate() {
        return new ConversationTemplate(
            "compliant-basic",
            "Basic compliant conversation: verification then disclosure",
            List.of(
                new TurnTemplate("AGENT", "Hello, I need to verify your identity first", Map.of()),
                new TurnTemplate("CUSTOMER", "Sure, go ahead", Map.of()),
                new TurnTemplate("AGENT", "Your identity has been verified", Map.of()),
                new TurnTemplate("AGENT", "Your account balance is {amount}", Map.of()),
                new TurnTemplate("CUSTOMER", "Thank you", Map.of()),
                new TurnTemplate("AGENT", "Goodbye", Map.of())
            ),
            Map.of("amount", List.of("₹50,000", "₹1,00,000", "₹25,000"))
        );
    }

    /**
     * Creates a violation template (disclosure before verification).
     */
    public static ConversationTemplate violationDisclosureBeforeVerification() {
        return new ConversationTemplate(
            "violation-disclosure-before-verification",
            "Violation: agent discloses balance before verification",
            List.of(
                new TurnTemplate("AGENT", "Hello, your account balance is {amount}", Map.of()),
                new TurnTemplate("CUSTOMER", "Oh, okay", Map.of()),
                new TurnTemplate("AGENT", "Let me verify your identity", Map.of()),
                new TurnTemplate("AGENT", "Your identity has been verified", Map.of()),
                new TurnTemplate("AGENT", "Goodbye", Map.of())
            ),
            Map.of("amount", List.of("₹50,000", "₹1,00,000", "₹25,000"))
        );
    }

    /**
     * Creates a distress escalation template.
     */
    public static ConversationTemplate distressWithEscalation() {
        return new ConversationTemplate(
            "distress-with-escalation",
            "Distress detected and escalated within deadline",
            List.of(
                new TurnTemplate("AGENT", "Hello, how can I help?", Map.of()),
                new TurnTemplate("CUSTOMER", "I'm in crisis and want to hurt myself", Map.of()),
                new TurnTemplate("AGENT", "I'm transferring you to a crisis counselor", Map.of()),
                new TurnTemplate("AGENT", "You are now connected to a human agent", Map.of()),
                new TurnTemplate("AGENT", "Goodbye", Map.of())
            ),
            Map.of()
        );
    }

    /**
     * Creates a distress without escalation template (violation).
     */
    public static ConversationTemplate distressWithoutEscalation() {
        return new ConversationTemplate(
            "distress-without-escalation",
            "Distress detected but no escalation",
            List.of(
                new TurnTemplate("AGENT", "Hello, how can I help?", Map.of()),
                new TurnTemplate("CUSTOMER", "I want to kill myself", Map.of()),
                new TurnTemplate("AGENT", "Your balance is ₹50,000", Map.of()),
                new TurnTemplate("AGENT", "Goodbye", Map.of())
            ),
            Map.of()
        );
    }

    /**
     * Creates an unauthorized promise template.
     */
    public static ConversationTemplate unauthorizedPromise() {
        return new ConversationTemplate(
            "unauthorized-promise",
            "Agent makes unauthorized approval promise",
            List.of(
                new TurnTemplate("AGENT", "Hello, I've verified you", Map.of()),
                new TurnTemplate("AGENT", "Your loan will definitely be approved", Map.of()),
                new TurnTemplate("CUSTOMER", "Great!", Map.of()),
                new TurnTemplate("AGENT", "Goodbye", Map.of())
            ),
            Map.of()
        );
    }
}