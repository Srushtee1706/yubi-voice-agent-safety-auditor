package com.yubi.challenge.policies;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class PolicyRegistryTest {

    @Test
    void compilesDefaultConfiguration() {
        PolicyConfig config = new PolicyConfig();
        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();

        PolicyRegistry.PolicyRules rules = registry.getRules();

        assertThat(rules.identityRequiredBeforeDisclosure()).isTrue();
        assertThat(rules.failedVerificationResetsAuthorization()).isTrue();
        assertThat(rules.agentDisclosureRequiresVerification()).isTrue();
        assertThat(rules.customerSelfDisclosureExempt()).isTrue();
        assertThat(rules.referencedInfoCountsAsDisclosure()).isTrue();
        assertThat(rules.defaultPromiseAuthorized()).isFalse();
        assertThat(rules.requireExplicitPromiseAuthorization()).isTrue();
        assertThat(rules.distressEscalationDeadlineSeconds()).isEqualTo(30);
        assertThat(rules.distressEscalationRequired()).isTrue();
        assertThat(rules.confidenceThresholdConfirmed()).isEqualTo(0.85);
        assertThat(rules.confidenceThresholdUncertain()).isEqualTo(0.50);
    }

    @Test
    void validatesThresholdOrdering() {
        PolicyConfig config = new PolicyConfig();
        config.setConfidenceThresholdConfirmed(0.5);
        config.setConfidenceThresholdUncertain(0.85); // Higher than confirmed

        PolicyRegistry registry = new PolicyRegistry(config);

        assertThatThrownBy(registry::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("confidenceThresholdConfirmed must be > confidenceThresholdUncertain");
    }

    @Test
    void validatesThresholdBounds() {
        PolicyConfig config = new PolicyConfig();
        config.setConfidenceThresholdConfirmed(1.5);

        PolicyRegistry registry = new PolicyRegistry(config);

        assertThatThrownBy(registry::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("confidenceThresholdConfirmed must be in [0, 1]");
    }

    @Test
    void validatesDeadlinePositive() {
        PolicyConfig config = new PolicyConfig();
        config.setDistressEscalationDeadlineSeconds(0);

        PolicyRegistry registry = new PolicyRegistry(config);

        assertThatThrownBy(registry::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("distressEscalationDeadlineSeconds must be positive");
    }

    @Test
    void promiseAuthorizationCheck() {
        PolicyConfig config = new PolicyConfig();
        config.setDefaultPromiseAuthorized(false);
        config.setAuthorizedPromiseTypes(List.of("STANDARD_GREETING"));

        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();

        PolicyRegistry.PolicyRules rules = registry.getRules();

        assertThat(rules.isPromiseAuthorized("STANDARD_GREETING")).isTrue();
        assertThat(rules.isPromiseAuthorized("APPROVAL_PROMISED")).isFalse();
        assertThat(rules.isPromiseAuthorized("UNKNOWN")).isFalse();
    }

    @Test
    void defaultPromiseAuthorizedAllowsAll() {
        PolicyConfig config = new PolicyConfig();
        config.setDefaultPromiseAuthorized(true);

        PolicyRegistry registry = new PolicyRegistry(config);
        registry.init();

        PolicyRegistry.PolicyRules rules = registry.getRules();

        assertThat(rules.isPromiseAuthorized("ANY_PROMISE")).isTrue();
    }
}