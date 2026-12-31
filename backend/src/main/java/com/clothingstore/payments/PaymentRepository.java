package com.clothingstore.payments;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PaymentRepository {

    enum Status {
        ACCEPTED,
        REFUND_DUE,
        REFUNDED
    }

    record PaymentOrder(UUID orderId, String razorpayOrderId, long amountPaise) {}

    private static final String PAYMENT_ORDER = "select order_id, razorpay_order_id, amount_paise from payment_order ";

    private final JdbcClient jdbc;

    PaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<PaymentOrder> find(UUID orderId) {
        return jdbc.sql(PAYMENT_ORDER + "where order_id = :id")
                .param("id", orderId)
                .query(PaymentOrder.class)
                .optional();
    }

    /** Locks the row, so everything that happens to one order's payments happens one after another. */
    Optional<PaymentOrder> lock(String razorpayOrderId) {
        return jdbc.sql(PAYMENT_ORDER + "where razorpay_order_id = :id for update")
                .param("id", razorpayOrderId)
                .query(PaymentOrder.class)
                .optional();
    }

    /** Keeps the first one if two requests get here together. */
    void insertIfAbsent(PaymentOrder order) {
        jdbc.sql("""
                        insert into payment_order (order_id, razorpay_order_id, amount_paise)
                        values (:order, :razorpay, :amount) on conflict (order_id) do nothing""")
                .param("order", order.orderId())
                .param("razorpay", order.razorpayOrderId())
                .param("amount", order.amountPaise())
                .update();
    }

    boolean exists(String paymentId) {
        return jdbc.sql("select exists (select 1 from payment where id = :id)")
                .param("id", paymentId)
                .query(Boolean.class)
                .single();
    }

    void insert(RazorpayPayment payment, UUID orderId, Status status) {
        jdbc.sql("""
                        insert into payment (id, order_id, amount_paise, currency, status)
                        values (:id, :order, :amount, :currency, :status)""")
                .param("id", payment.id())
                .param("order", orderId)
                .param("amount", payment.amount())
                .param("currency", payment.currency())
                .param("status", status.name())
                .update();
    }

    List<Status> statuses(UUID orderId) {
        return jdbc.sql("select status from payment where order_id = :id")
                .param("id", orderId)
                .query((row, i) -> Status.valueOf(row.getString("status")))
                .list();
    }

    List<String> findRefundsDue(int limit) {
        return jdbc.sql("select id from payment where status = 'REFUND_DUE' order by created_at limit :limit")
                .param("limit", limit)
                .query(String.class)
                .list();
    }

    void markRefunded(String paymentId, String refundId) {
        jdbc.sql("update payment set status = 'REFUNDED', refund_id = :refund where id = :id")
                .param("refund", refundId)
                .param("id", paymentId)
                .update();
    }

    /**
     * Orders without any payment that we have not asked Razorpay about for a while. A day is enough:
     * Razorpay also repeats its own messages for 24 hours.
     */
    List<PaymentOrder> claimUnchecked(int limit) {
        return jdbc.sql("""
                        update payment_order set checked_at = now() where order_id in (
                            select o.order_id from payment_order o
                            where o.checked_at < now() - interval '3 minutes'
                              and o.created_at > now() - interval '1 day'
                              and not exists (select 1 from payment p where p.order_id = o.order_id)
                            order by o.checked_at limit :limit for update skip locked)
                        returning order_id, razorpay_order_id, amount_paise""").param("limit", limit).query(PaymentOrder.class).list();
    }

    /** Returns false if this message was handled before. */
    boolean rememberEvent(String eventId) {
        return jdbc.sql("insert into webhook_event (id) values (:id) on conflict (id) do nothing")
                        .param("id", eventId)
                        .update()
                == 1;
    }

    void forgetOldEvents() {
        jdbc.sql("delete from webhook_event where received_at < now() - interval '7 days'")
                .update();
    }
}
