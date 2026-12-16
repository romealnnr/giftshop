package com.giftshop.backend.checkout;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * The payment provider could not open a payment page. 502 Bad Gateway: our server
 * works, but a service it depends on failed. The detail stays generic: the
 * provider's own error message is logged, never sent to the client.
 */
public class PaymentProviderException extends ErrorResponseException {

    public PaymentProviderException(Throwable cause) {
        super(HttpStatus.BAD_GATEWAY,
            ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The payment provider is unavailable, please try again"),
            cause);
    }
}
