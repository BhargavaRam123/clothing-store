package com.clothingstore;

import com.clothingstore.auth.SignedIn;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

/** Products and customers for tests, and one place that knows how to empty the shop again. */
public final class TestShop {

    /** Stands in for the auth module's own user class, which other modules cannot see. */
    public static final class Customer extends User implements SignedIn {

        private static final long serialVersionUID = 1L;
        private final UUID id;

        Customer(UUID id) {
            super(id + "@example.com", "unused", AuthorityUtils.createAuthorityList("ROLE_CUSTOMER"));
            this.id = id;
        }

        @Override
        public UUID getId() {
            return id;
        }
    }

    private final JdbcTemplate jdbc;

    public TestShop(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Call this before every test. Relying on the previous test to tidy up hides mistakes. */
    public void clear() {
        jdbc.execute("""
                truncate webhook_event, payment, payment_order, order_line, customer_order,
                         product_image, product_variant, product""");
        jdbc.update("delete from account where email like '%@orders.test'");
    }

    public Customer customer() {
        var id = UUID.randomUUID();
        jdbc.update(
                "insert into account (id, email, full_name, password_hash, role) values (?, ?, 'Test', 'x', 'CUSTOMER')",
                id,
                id + "@orders.test");
        return new Customer(id);
    }

    public UUID variant(String name, long price, int stock) {
        var product = UUID.randomUUID();
        var variant = UUID.randomUUID();
        jdbc.update("""
                insert into product (id, slug, name, description, category, price_paise, status, version)
                values (?, ?, ?, 'x', 'SHIRTS', ?, 'ACTIVE', 0)""", product, product.toString(), name, price);
        jdbc.update(
                "insert into product_variant (id, product_id, size, colour, stock) values (?, ?, 'M', 'Blue', ?)",
                variant,
                product,
                stock);
        return variant;
    }

    public int stockOf(UUID variant) {
        return jdbc.queryForObject("select stock from product_variant where id = ?", Integer.class, variant);
    }
}
