package com.giftshop.backend.order;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only access to the buyer's gift cards.
 *
 * <p>There is no POST here on purpose: gift cards are only created once a payment
 * is confirmed by Stripe (POST /api/checkouts, then the signed webhook).
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public List<Order> getMine(@AuthenticationPrincipal Jwt jwt) {
        return orderService.getAllForUser(currentUserId(jwt));
    }

    @GetMapping("/{id}")
    public Order getById(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return orderService.getById(id, currentUserId(jwt));
    }

    private static UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
