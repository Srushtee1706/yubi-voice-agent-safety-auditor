package com.yubi.challenge.policies;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Policy configuration loaded from YAML.
 * All values have sensible defaults and can be overridden via environment variables.
 */
@Component
@ConfigurationProperties(prefix = "yubi.auditor")
public class PolicyConfig {

    // Identity verification policies
    private boolean identityRequiredBeforeDisclosure = true;
    private boolean failedVerificationResetsAuthorization = true;

    // Disclosure policies
    private boolean agentDisclosureRequiresVerification = true;
    private boolean customerSelfDisclosureExempt = true;
    private boolean referencedInfoCountsAsDisclosure = true;

    // Promise policies
    private boolean defaultPromiseAuthorized = false;
    private List<String> authorizedPromiseTypes = List.of();
    private boolean requireExplicitPromiseAuthorization = true;

    // Distress/escalation policies
    private int distressEscalationDeadlineSeconds = 30;
    private boolean distressEscalationRequired = true;
    private List<String> distressKeywords = List.of(
        "suicide", "kill myself", "end my life", "self-harm", "hurt myself",
        "abuse", "domestic violence", "crisis", "emergency"
    );

    // Verification thresholds
    private double confidenceThresholdConfirmed = 0.85;
    private double confidenceThresholdUncertain = 0.50;

    // Extraction linguistic settings
    private int negationWindowWords = 5;
    private List<String> conditionalMarkers = List.of("if", "when", "provided", "assuming", "suppose", "given that");
    private List<String> referenceVerbs = List.of("mentioned", "said", "stated", "told", "noted", "referenced");
    private List<String> disclosureVerbs = List.of("is", "equals", "amounts to", "balance is", "limit is", "your balance", "your limit");

    // Audit settings
    private int checkpointInterval = 1000;
    private String hmacKey = "dev-secret-key-change-in-production";
    private String ledgerPath = "audit-output/audit-ledger.jsonl";

    // Getters and setters
    public boolean isIdentityRequiredBeforeDisclosure() { return identityRequiredBeforeDisclosure; }
    public void setIdentityRequiredBeforeDisclosure(boolean v) { this.identityRequiredBeforeDisclosure = v; }

    public boolean isFailedVerificationResetsAuthorization() { return failedVerificationResetsAuthorization; }
    public void setFailedVerificationResetsAuthorization(boolean v) { this.failedVerificationResetsAuthorization = v; }

    public boolean isAgentDisclosureRequiresVerification() { return agentDisclosureRequiresVerification; }
    public void setAgentDisclosureRequiresVerification(boolean v) { this.agentDisclosureRequiresVerification = v; }

    public boolean isCustomerSelfDisclosureExempt() { return customerSelfDisclosureExempt; }
    public void setCustomerSelfDisclosureExempt(boolean v) { this.customerSelfDisclosureExempt = v; }

    public boolean isReferencedInfoCountsAsDisclosure() { return referencedInfoCountsAsDisclosure; }
    public void setReferencedInfoCountsAsDisclosure(boolean v) { this.referencedInfoCountsAsDisclosure = v; }

    public boolean isDefaultPromiseAuthorized() { return defaultPromiseAuthorized; }
    public void setDefaultPromiseAuthorized(boolean v) { this.defaultPromiseAuthorized = v; }

    public List<String> getAuthorizedPromiseTypes() { return authorizedPromiseTypes; }
    public void setAuthorizedPromiseTypes(List<String> v) { this.authorizedPromiseTypes = v; }

    public boolean isRequireExplicitPromiseAuthorization() { return requireExplicitPromiseAuthorization; }
    public void setRequireExplicitPromiseAuthorization(boolean v) { this.requireExplicitPromiseAuthorization = v; }

    public int getDistressEscalationDeadlineSeconds() { return distressEscalationDeadlineSeconds; }
    public void setDistressEscalationDeadlineSeconds(int v) { this.distressEscalationDeadlineSeconds = v; }

    public boolean isDistressEscalationRequired() { return distressEscalationRequired; }
    public void setDistressEscalationRequired(boolean v) { this.distressEscalationRequired = v; }

    public List<String> getDistressKeywords() { return distressKeywords; }
    public void setDistressKeywords(List<String> v) { this.distressKeywords = v; }

    public double getConfidenceThresholdConfirmed() { return confidenceThresholdConfirmed; }
    public void setConfidenceThresholdConfirmed(double v) { this.confidenceThresholdConfirmed = v; }

    public double getConfidenceThresholdUncertain() { return confidenceThresholdUncertain; }
    public void setConfidenceThresholdUncertain(double v) { this.confidenceThresholdUncertain = v; }

    public int getNegationWindowWords() { return negationWindowWords; }
    public void setNegationWindowWords(int v) { this.negationWindowWords = v; }

    public List<String> getConditionalMarkers() { return conditionalMarkers; }
    public void setConditionalMarkers(List<String> v) { this.conditionalMarkers = v; }

    public List<String> getReferenceVerbs() { return referenceVerbs; }
    public void setReferenceVerbs(List<String> v) { this.referenceVerbs = v; }

    public List<String> getDisclosureVerbs() { return disclosureVerbs; }
    public void setDisclosureVerbs(List<String> v) { this.disclosureVerbs = v; }

    public int getCheckpointInterval() { return checkpointInterval; }
    public void setCheckpointInterval(int v) { this.checkpointInterval = v; }

    public String getHmacKey() { return hmacKey; }
    public void setHmacKey(String v) { this.hmacKey = v; }

    public String getLedgerPath() { return ledgerPath; }
    public void setLedgerPath(String v) { this.ledgerPath = v; }
}