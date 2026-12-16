package com.giftshop.backend.checkout;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The purchase identified by this Idempotency-Key is already paid or expired. */
public class CheckoutNotPendingException extends ErrorResponseException {

    public CheckoutNotPendingException() {
        super(HttpStatus.CONFLICT,
            ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "This purchase is already completed or expired: start a new one"),
            null);
    }
}
