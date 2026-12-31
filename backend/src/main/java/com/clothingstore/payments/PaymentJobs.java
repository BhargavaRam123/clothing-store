package com.clothingstore.payments;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Catches everything that went wrong the first time. Safe to run on several servers at once. */
@Component
class PaymentJobs {

    private static final Logger log = LoggerFactory.getLogger(PaymentJobs.class);
    private static final int BATCH = 20;

    private final PaymentRepository payments;
    private final PaymentService service;
    private final RazorpayClient razorpay;
    private final RazorpayProperties properties;

    PaymentJobs(
            PaymentRepository payments,
            PaymentService service,
            RazorpayClient razorpay,
            RazorpayProperties properties) {
        this.payments = payments;
        this.service = service;
        this.razorpay = razorpay;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    void run() {
        if (properties.configured()) {
            findMissedPayments();
            sendRefunds();
        }
    }

    /** Webhooks can get lost, and customers can close the page right after paying. */
    void findMissedPayments() {
        for (var order : payments.claimUnchecked(BATCH)) {
            attempt("check Razorpay order " + order.razorpayOrderId(), () -> service.check(order));
        }
    }

    void sendRefunds() {
        for (var paymentId : payments.findRefundsDue(BATCH)) {
            attempt("refund payment " + paymentId, () -> {
                payments.markRefunded(paymentId, razorpay.refund(paymentId));
                log.info("Refunded payment {}", paymentId);
            });
        }
    }

    @Scheduled(fixedDelayString = "PT24H", initialDelayString = "PT5M")
    void forgetOldEvents() {
        payments.forgetOldEvents();
    }

    /** One failure must not stop the rest. Everything is tried again on a later run. */
    private static void attempt(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.error("Could not {}; will try again", what, e);
        }
    }
}
