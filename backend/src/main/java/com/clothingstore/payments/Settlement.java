package com.clothingstore.payments;

import com.clothingstore.orders.Orders;
import com.clothingstore.payments.PaymentRepository.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one place where money meets an order. The browser, the webhook and the regular check all end up here,
 * in any order and any number of times, and each payment still counts exactly once.
 */
@Component
class Settlement {

    private static final Logger log = LoggerFactory.getLogger(Settlement.class);

    private final PaymentRepository payments;
    private final Orders orders;

    Settlement(PaymentRepository payments, Orders orders) {
        this.payments = payments;
        this.orders = orders;
    }

    /** Handles a webhook message once, together with its payment: either both are saved or neither is. */
    @Transactional
    void settleEvent(String eventId, RazorpayPayment payment) {
        if (payments.rememberEvent(eventId)) {
            settle(payment);
        }
    }

    @Transactional
    void settle(RazorpayPayment payment) {
        if (!payment.captured()) {
            return; // Failed attempts change nothing: the customer can try again.
        }
        var order = payments.lock(payment.orderId()).orElse(null);
        if (order == null) {
            log.warn("Payment {} is for an unknown Razorpay order {}", payment.id(), payment.orderId());
            return;
        }
        if (payments.exists(payment.id())) {
            return;
        }
        var correct = payment.amount() == order.amountPaise() && "INR".equals(payment.currency());
        if (correct && orders.confirmPaid(order.orderId())) {
            payments.insert(payment, order.orderId(), Status.ACCEPTED);
            log.info("Payment {} accepted for order {}", payment.id(), order.orderId());
        } else {
            payments.insert(payment, order.orderId(), Status.REFUND_DUE);
            log.warn("Payment {} for order {} will be refunded", payment.id(), order.orderId());
        }
    }
}
