package com.giftshop.backend.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Stripe credentials. Validated at startup: the application refuses to start
 * with a missing or malformed key, instead of failing at the first payment.
 *
 * @param secretKey     secret (sk_) or restricted (rk_) API key
 * @param webhookSecret signing secret of the webhook endpoint (whsec_)
 * @param allowLiveKeys must be explicitly true to accept a live key
 */
@Validated
@ConfigurationProperties(prefix = "stripe")
public record StripeProperties(
    @NotBlank @Pattern(regexp = "(sk|rk)_(test|live)_\\w+") String secretKey,
    @NotBlank @Pattern(regexp = "whsec_\\w+") String webhookSecret,
    boolean allowLiveKeys
) {

    public boolean isLiveKey() {
        return secretKey.startsWith("sk_live_") || secretKey.startsWith("rk_live_");
    }

    @Override
    public String toString() {
        return "StripeProperties[secretKey=***, webhookSecret=***, allowLiveKeys=" + allowLiveKeys + "]";
    }
}
