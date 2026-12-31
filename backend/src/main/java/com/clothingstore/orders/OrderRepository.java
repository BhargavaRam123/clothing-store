package com.clothingstore.orders;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class OrderRepository {

    record Summary(
            UUID id,
            String number,
            OrderStatus status,
            long totalPaise,
            int items,
            String recipient,
            Instant createdAt) {}

    record Page(List<Summary> items, int page, int pageSize, long totalItems) {}

    private static final String SUMMARY = """
            select o.id, o.number, o.status, o.total_paise, o.recipient, o.created_at,
                   (select sum(l.quantity) from order_line l where l.order_id = o.id) as items
            from customer_order o
            """;
    private static final String NEWEST_FIRST = " order by o.created_at desc, o.id limit :limit offset :offset";

    private final JdbcClient jdbc;

    OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Makes other checkouts by the same customer wait until this transaction ends. */
    void lockCustomer(UUID accountId) {
        jdbc.sql("select 1 from account where id = :id for update")
                .param("id", accountId)
                .query(Integer.class)
                .single();
    }

    Optional<Order> findByKey(UUID accountId, UUID idempotencyKey) {
        return find("account_id = :account and idempotency_key = :key", accountId, "key", idempotencyKey);
    }

    /** Only the customer's own order, so nobody can read another person's address by guessing numbers. */
    Optional<Order> findOwn(UUID accountId, String number) {
        return find("account_id = :account and number = :number", accountId, "number", number);
    }

    Optional<Order> findById(UUID id) {
        return find("id = :id and cast(:account as uuid) is null", null, "id", id);
    }

    int countUnpaid(UUID accountId) {
        return jdbc.sql(
                        "select count(*) from customer_order where account_id = :account and status = 'AWAITING_PAYMENT'")
                .param("account", accountId)
                .query(Integer.class)
                .single();
    }

    void insert(Order order, UUID idempotencyKey) {
        var address = order.address();
        jdbc.sql("""
                        insert into customer_order (id, number, account_id, idempotency_key, status, total_paise,
                            recipient, phone, address_line1, address_line2, city, state, pincode, created_at, expires_at)
                        values (:id, :number, :account, :key, :status, :total,
                            :recipient, :phone, :line1, :line2, :city, :state, :pincode, :created, :expires)""")
                .param("id", order.id())
                .param("number", order.number())
                .param("account", order.accountId())
                .param("key", idempotencyKey)
                .param("status", order.status().name())
                .param("total", order.totalPaise())
                .param("recipient", address.recipient().strip())
                .param("phone", address.phone())
                .param("line1", address.line1().strip())
                .param("line2", address.line2().strip())
                .param("city", address.city().strip())
                .param("state", address.state())
                .param("pincode", address.pincode())
                .param("created", OffsetDateTime.ofInstant(order.createdAt(), ZoneOffset.UTC))
                .param("expires", OffsetDateTime.ofInstant(order.expiresAt(), ZoneOffset.UTC))
                .update();
        for (var line : order.lines()) {
            jdbc.sql("""
                            insert into order_line
                                (order_id, variant_id, product_name, size, colour, unit_price_paise, quantity)
                            values (:order, :variant, :name, :size, :colour, :price, :quantity)""")
                    .param("order", order.id())
                    .param("variant", line.variantId())
                    .param("name", line.name())
                    .param("size", line.size())
                    .param("colour", line.colour())
                    .param("price", line.unitPricePaise())
                    .param("quantity", line.quantity())
                    .update();
        }
    }

    /**
     * Moves an order only if it is still in the expected state. When two things happen at once, such as
     * paying and expiring, exactly one of them gets true.
     */
    boolean move(UUID id, OrderStatus from, OrderStatus to) {
        return jdbc.sql("update customer_order set status = :to where id = :id and status = :from")
                        .param("to", to.name())
                        .param("from", from.name())
                        .param("id", id)
                        .update()
                == 1;
    }

    List<UUID> findExpired(Instant now, int limit) {
        return jdbc.sql("""
                        select id from customer_order
                        where status = 'AWAITING_PAYMENT' and expires_at <= :now order by expires_at limit :limit""")
                .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
                .param("limit", limit)
                .query(UUID.class)
                .list();
    }

    Page ofCustomer(UUID accountId, int page, int pageSize) {
        return page(" where o.account_id = :filter", accountId, page, pageSize);
    }

    Page all(OrderStatus status, int page, int pageSize) {
        return page(
                " where (cast(:filter as text) is null or o.status = :filter)",
                status == null ? null : status.name(),
                page,
                pageSize);
    }

    private Page page(String where, Object filter, int page, int pageSize) {
        var items = jdbc.sql(SUMMARY + where + NEWEST_FIRST)
                .param("filter", filter)
                .param("limit", pageSize)
                .param("offset", page * pageSize)
                .query((row, i) -> new Summary(
                        row.getObject("id", UUID.class),
                        row.getString("number"),
                        OrderStatus.valueOf(row.getString("status")),
                        row.getLong("total_paise"),
                        row.getInt("items"),
                        row.getString("recipient"),
                        instant(row, "created_at")))
                .list();
        var total = jdbc.sql("select count(*) from customer_order o" + where)
                .param("filter", filter)
                .query(Long.class)
                .single();
        return new Page(items, page, pageSize, total);
    }

    private Optional<Order> find(String where, UUID accountId, String name, Object value) {
        return jdbc.sql("select * from customer_order where " + where)
                .param("account", accountId)
                .param(name, value)
                .query((row, i) -> {
                    var id = row.getObject("id", UUID.class);
                    return new Order(
                            id,
                            row.getString("number"),
                            row.getObject("account_id", UUID.class),
                            OrderStatus.valueOf(row.getString("status")),
                            row.getLong("total_paise"),
                            new Address(
                                    row.getString("recipient"),
                                    row.getString("phone"),
                                    row.getString("address_line1"),
                                    row.getString("address_line2"),
                                    row.getString("city"),
                                    row.getString("state"),
                                    row.getString("pincode")),
                            instant(row, "created_at"),
                            instant(row, "expires_at"),
                            lines(id));
                })
                .optional();
    }

    private List<Order.Line> lines(UUID orderId) {
        return jdbc.sql("""
                        select variant_id, product_name, size, colour, unit_price_paise, quantity
                        from order_line where order_id = :id order by product_name, colour, size""")
                .param("id", orderId)
                .query((row, i) -> new Order.Line(
                        row.getObject("variant_id", UUID.class),
                        row.getString("product_name"),
                        row.getString("size"),
                        row.getString("colour"),
                        row.getLong("unit_price_paise"),
                        row.getInt("quantity")))
                .list();
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }
}
