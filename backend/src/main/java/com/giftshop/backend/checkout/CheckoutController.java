package com.giftshop.backend.checkout;

import java.time.Duration;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.giftshop.backend.security.RateLimiter;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/checkouts")
public class CheckoutController {

    static final int CHECKOUTS_PER_MINUTE = 10;

    private final CheckoutService checkoutService;
    private final RateLimiter rateLimiter;

    public CheckoutController(CheckoutService checkoutService, RateLimiter rateLimiter) {
        this.checkoutService = checkoutService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Starts a purchase and returns the Stripe payment page to redirect the buyer to.
     *
     * The client generates one Idempotency-Key (a UUID) per purchase intent and
     * sends the same key when it retries: a double click or a network retry never
     * creates two payments.
     */
    @PostMapping
    public CheckoutStarted start(@RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                 @Valid @RequestBody CreateCheckoutRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        // Each new checkout calls Stripe: limit how fast one user can create them
        rateLimiter.check("checkout", userId.toString(), CHECKOUTS_PER_MINUTE, Duration.ofMinutes(1));
        return checkoutService.start(userId, request.giftCardId(), idempotencyKey);
    }
}
