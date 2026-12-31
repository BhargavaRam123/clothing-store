package com.clothingstore.payments;

import com.clothingstore.orders.Orders;
import com.clothingstore.orders.PayableOrder;
import com.clothingstore.payments.PaymentRepository.PaymentOrder;
import com.clothingstore.payments.PaymentRepository.Status;
import com.clothingstore.shared.ConflictException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
class PaymentService {

    /** What the browser needs to open the payment window. The key ID is public; the secret never leaves. */
    record Checkout(
            String scriptUrl,
            String keyId,
            String razorpayOrderId,
            long amountPaise,
            String currency,
            long secondsLeft,
            String name,
            String phone) {}

    enum State {
        /** Payments are switched off. */
        CLOSED,
        /** Nothing has been paid. */
        UNPAID,
        PAID,
        /** The money arrived too late, twice or in the wrong amount, and is on its way back. */
        REFUNDING,
        REFUNDED
    }

    private final Orders orders;
    private final PaymentRepository payments;
    private final RazorpayClient razorpay;
    private final Settlement settlement;
    private final RazorpayProperties properties;
    private final Clock clock;

    PaymentService(
            Orders orders,
            PaymentRepository payments,
            RazorpayClient razorpay,
            Settlement settlement,
            RazorpayProperties properties,
            Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.razorpay = razorpay;
        this.settlement = settlement;
        this.properties = properties;
        this.clock = clock;
    }

    Checkout start(UUID accountId, String number) {
        var order = orders.findPayable(accountId, number);
        if (!properties.configured()) {
            throw new ConflictException("Online payment is not open yet.");
        }
        long secondsLeft = Duration.between(clock.instant(), order.expiresAt()).toSeconds();
        if (!order.awaitingPayment() || secondsLeft <= 0) {
            throw new ConflictException("This order can no longer be paid.");
        }
        var paymentOrder = payments.find(order.id()).orElseGet(() -> create(order));
        return new Checkout(
                properties.checkoutScript().toString(),
                properties.keyId(),
                paymentOrder.razorpayOrderId(),
                paymentOrder.amountPaise(),
                "INR",
                secondsLeft,
                order.recipient(),
                order.phone());
    }

    /** Called by the browser after paying. Its word is not enough, so we check the signature and then ask Razorpay. */
    void confirm(UUID accountId, String number, String paymentId, String signature) {
        var order = orders.findPayable(accountId, number);
        var paymentOrder = payments.find(order.id())
                .orElseThrow(() -> new ConflictException("No payment was started for this order."));
        var message = paymentOrder.razorpayOrderId() + "|" + paymentId;
        if (!Signatures.matches(properties.keySecret(), message.getBytes(StandardCharsets.UTF_8), signature)) {
            throw new ConflictException("This payment could not be verified.");
        }
        check(paymentOrder);
    }

    State state(UUID accountId, String number) {
        var statuses = payments.statuses(orders.findPayable(accountId, number).id());
        if (statuses.contains(Status.ACCEPTED)) {
            return State.PAID;
        }
        if (statuses.contains(Status.REFUND_DUE)) {
            return State.REFUNDING;
        }
        if (statuses.contains(Status.REFUNDED)) {
            return State.REFUNDED;
        }
        return properties.configured() ? State.UNPAID : State.CLOSED;
    }

    /** Asks Razorpay what was really paid. */
    void check(PaymentOrder paymentOrder) {
        razorpay.payments(paymentOrder.razorpayOrderId()).forEach(settlement::settle);
    }

    private PaymentOrder create(PayableOrder order) {
        // If the answer gets lost we simply make another one, so the receipt must differ each time. The
        // forgotten one is harmless: no customer ever sees it, so nobody can pay it.
        var receipt = order.number() + "-" + UUID.randomUUID().toString().substring(0, 8);
        var razorpayOrderId = razorpay.createOrder(order.totalPaise(), receipt);
        payments.insertIfAbsent(new PaymentOrder(order.id(), razorpayOrderId, order.totalPaise()));
        return payments.find(order.id()).orElseThrow();
    }
}
