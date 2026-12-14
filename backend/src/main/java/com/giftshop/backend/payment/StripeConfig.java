package com.giftshop.backend.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.stripe.StripeClient;

@Configuration
@EnableConfigurationProperties(StripeProperties.class)
public class StripeConfig {

    private static final Logger log = LoggerFactory.getLogger(StripeConfig.class);

    /**
     * One StripeClient instance for the whole application, injected where needed.
     * Preferred over the static Stripe.apiKey: no global mutable state, and easy
     * to replace with a mock in tests.
     */
    @Bean
    StripeClient stripeClient(StripeProperties properties) {
        if (properties.isLiveKey() && !properties.allowLiveKeys()) {
            // Never put the key itself in an exception message: it would end up in the logs
            throw new IllegalStateException(
                "A live Stripe key is configured but stripe.allow-live-keys is false: refusing to start");
        }
        log.info("Stripe client configured in {} mode", properties.isLiveKey() ? "LIVE" : "test");
        return new StripeClient(properties.secretKey());
    }
}
