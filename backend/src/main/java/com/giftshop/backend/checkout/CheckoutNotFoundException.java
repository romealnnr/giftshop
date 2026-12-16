package com.giftshop.backend.checkout;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Unknown checkout, or another user's: both are 404, so ids cannot be probed. */
public class CheckoutNotFoundException extends ErrorResponseException {

    public CheckoutNotFoundException() {
        super(HttpStatus.NOT_FOUND,
            ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Checkout not found"),
            null);
    }
}
