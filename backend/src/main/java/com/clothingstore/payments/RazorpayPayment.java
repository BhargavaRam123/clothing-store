package com.clothingstore.payments;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A payment as Razorpay describes it, both in its API and in its webhooks. */
record RazorpayPayment(
        String id, @JsonProperty("order_id") String orderId, long amount, String currency, String status) {

    /** Only captured money is really ours. "Authorized" money can still go back to the customer. */
    boolean captured() {
        return "captured".equals(status);
    }
}
