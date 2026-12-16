package com.giftshop.backend.checkout;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * @param publicUrl  scheme and host of the frontend, without a path ("https://shop.example")
 * @param sessionTtl how long the buyer has to pay on the Stripe page
 */
@Validated
@ConfigurationProperties(prefix = "checkout")
public record CheckoutProperties(
    @NotNull @Pattern(regexp = "https?://[^/?#]+") String publicUrl,
    @NotNull Duration sessionTtl
) {
}
