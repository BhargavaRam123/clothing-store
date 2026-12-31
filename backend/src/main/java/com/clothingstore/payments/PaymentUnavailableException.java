package com.clothingstore.payments;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Razorpay could not be reached or gave an unexpected answer. Trying again later may work. */
class PaymentUnavailableException extends ErrorResponseException {

    private static final long serialVersionUID = 1L;

    PaymentUnavailableException(Throwable cause) {
        super(
                HttpStatus.SERVICE_UNAVAILABLE,
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Payments are not available right now. Please try again in a few minutes."),
                cause);
    }
}
