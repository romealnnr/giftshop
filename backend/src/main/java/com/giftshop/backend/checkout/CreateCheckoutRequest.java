package com.giftshop.backend.checkout;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Only the gift card: the price comes from the database, the buyer from the token. */
public record CreateCheckoutRequest(@NotNull @Positive Long giftCardId) {
}
