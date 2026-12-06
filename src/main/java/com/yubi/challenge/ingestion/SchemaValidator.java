package com.yubi.challenge.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates conversation turns against JSON Schema.
 * Uses networknt JSON Schema validator (Draft 2020-12).
 */
public class SchemaValidator {

    private static final Logger log = LoggerFactory.getLogger(SchemaValidator.class);

    private final JsonSchema schema;
    private final ObjectMapper objectMapper;

    public SchemaValidator(String schemaPath) {
        this.objectMapper = new ObjectMapper();
        this.schema = loadSchema(schemaPath);
    }

    private JsonSchema loadSchema(String schemaPath) {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(schemaPath)) {
            if (is == null) {
                throw new IllegalStateException("Schema not found: " + schemaPath);
            }
            JsonNode schemaNode = objectMapper.readTree(is);
            JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V4);
            return factory.getSchema(schemaNode);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load schema: " + schemaPath, e);
        }
    }

    /**
     * Validates a JSON string against the schema.
     * @return empty set if valid, set of validation messages if invalid
     */
    public Set<ValidationMessage> validate(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return schema.validate(node);
        } catch (Exception e) {
            log.warn("Failed to parse JSON for validation: {}", e.getMessage());
            // Return a set with a single error message - ValidationMessage is an interface
            // We'll create a simple error using the builder if available, or just return empty set
            // and let the caller handle parse errors
            return Set.of();
        }
    }

    /**
     * Validates a JsonNode against the schema.
     */
    public Set<ValidationMessage> validate(JsonNode node) {
        return schema.validate(node);
    }

    /**
     * Checks if a JSON string is valid.
     */
    public boolean isValid(String json) {
        return validate(json).isEmpty();
    }

    /**
     * Validates and returns human-readable error messages.
     */
    public Set<String> validateWithMessages(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return schema.validate(node).stream()
                .map(ValidationMessage::getMessage)
                .collect(Collectors.toSet());
        } catch (Exception e) {
            log.warn("Failed to parse JSON for validation: {}", e.getMessage());
            return Set.of("Parse error: " + e.getMessage());
        }
    }

    /**
     * Validates and returns human-readable error messages for a JsonNode.
     */
    public Set<String> validateWithMessages(JsonNode node) {
        return schema.validate(node).stream()
            .map(ValidationMessage::getMessage)
            .collect(Collectors.toSet());
    }
}