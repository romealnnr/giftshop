package com.giftshop.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class StripeConfigTest {

    private final StripeConfig config = new StripeConfig();

    @Test
    void createsClient_withTestKey() {
        StripeProperties properties = new StripeProperties("sk_test_abc123", "whsec_abc123", false);

        assertThat(config.stripeClient(properties)).isNotNull();
    }

    @Test
    void refusesLiveKey_whenLiveKeysAreNotAllowed() {
        StripeProperties properties = new StripeProperties("sk_live_abc123", "whsec_abc123", false);

        assertThatThrownBy(() -> config.stripeClient(properties))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("refusing to start")
            .hasMessageNotContaining("sk_live_abc123");
    }

    @Test
    void refusesRestrictedLiveKey_whenLiveKeysAreNotAllowed() {
        StripeProperties properties = new StripeProperties("rk_live_abc123", "whsec_abc123", false);

        assertThatThrownBy(() -> config.stripeClient(properties))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsLiveKey_whenExplicitlyAllowed() {
        StripeProperties properties = new StripeProperties("sk_live_abc123", "whsec_abc123", true);

        assertThat(config.stripeClient(properties)).isNotNull();
    }

    @Test
    void toString_masksSecrets() {
        StripeProperties properties = new StripeProperties("sk_test_abc123", "whsec_abc123", false);

        assertThat(properties.toString())
            .doesNotContain("sk_test_abc123")
            .doesNotContain("whsec_abc123");
    }
}
