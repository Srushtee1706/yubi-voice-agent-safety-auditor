package com.yubi.challenge.policies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.*;

/**
 * Registry for policy configuration.
 * Validates and provides access to compiled policy rules.
 */
@Component
public class PolicyRegistry {

    private static final Logger log = LoggerFactory.getLogger(PolicyRegistry.class);

    private final PolicyConfig config;
    private volatile PolicyRules compiledRules;

    public PolicyRegistry(PolicyConfig config) {
        this.config = config;
    }

    @PostConstruct
    public void init() {
        validateAndCompile();
    }

    private void validateAndCompile() {
        // Validate thresholds
        if (config.getConfidenceThresholdConfirmed() <= config.getConfidenceThresholdUncertain()) {
            throw new IllegalStateException("confidenceThresholdConfirmed must be > confidenceThresholdUncertain");
        }
        if (config.getConfidenceThresholdConfirmed() < 0 || config.getConfidenceThresholdConfirmed() > 1) {
            throw new IllegalStateException("confidenceThresholdConfirmed must be in [0, 1]");
        }
        if (config.getConfidenceThresholdUncertain() < 0 || config.getConfidenceThresholdUncertain() > 1) {
            throw new IllegalStateException("confidenceThresholdUncertain must be in [0, 1]");
        }

        // Validate deadline
        if (config.getDistressEscalationDeadlineSeconds() <= 0) {
            throw new IllegalStateException("distressEscalationDeadlineSeconds must be positive");
        }

        // Validate checkpoint interval
        if (config.getCheckpointInterval() <= 0) {
            throw new IllegalStateException("checkpointInterval must be positive");
        }

        // Compile rules
        this.compiledRules = new PolicyRules(
            config.isIdentityRequiredBeforeDisclosure(),
            config.isFailedVerificationResetsAuthorization(),
            config.isAgentDisclosureRequiresVerification(),
            config.isCustomerSelfDisclosureExempt(),
            config.isReferencedInfoCountsAsDisclosure(),
            config.isDefaultPromiseAuthorized(),
            config.getAuthorizedPromiseTypes(),
            config.isRequireExplicitPromiseAuthorization(),
            config.getDistressEscalationDeadlineSeconds(),
            config.isDistressEscalationRequired(),
            config.getDistressKeywords(),
            config.getConfidenceThresholdConfirmed(),
            config.getConfidenceThresholdUncertain(),
            config.getNegationWindowWords(),
            config.getConditionalMarkers(),
            config.getReferenceVerbs(),
            config.getDisclosureVerbs(),
            config.getCheckpointInterval(),
            config.getHmacKey(),
            config.getLedgerPath()
        );

        log.info("Policy registry initialized with {} authorized promise types",
            compiledRules.authorizedPromiseTypes().size());
    }

    public PolicyRules getRules() {
        return compiledRules;
    }

    public PolicyConfig getConfig() {
        return config;
    }

    /**
     * Immutable compiled policy rules.
     */
    public record PolicyRules(
        boolean identityRequiredBeforeDisclosure,
        boolean failedVerificationResetsAuthorization,
        boolean agentDisclosureRequiresVerification,
        boolean customerSelfDisclosureExempt,
        boolean referencedInfoCountsAsDisclosure,
        boolean defaultPromiseAuthorized,
        List<String> authorizedPromiseTypes,
        boolean requireExplicitPromiseAuthorization,
        int distressEscalationDeadlineSeconds,
        boolean distressEscalationRequired,
        List<String> distressKeywords,
        double confidenceThresholdConfirmed,
        double confidenceThresholdUncertain,
        int negationWindowWords,
        List<String> conditionalMarkers,
        List<String> referenceVerbs,
        List<String> disclosureVerbs,
        int checkpointInterval,
        String hmacKey,
        String ledgerPath
    ) {
        public boolean isPromiseAuthorized(String promiseType) {
            return defaultPromiseAuthorized || authorizedPromiseTypes.contains(promiseType);
        }
    }
}