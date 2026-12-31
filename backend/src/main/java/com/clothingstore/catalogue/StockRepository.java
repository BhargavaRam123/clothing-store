package com.clothingstore.catalogue;

import com.clothingstore.shared.ConflictException;
import com.clothingstore.shared.NotFoundException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class StockRepository {

    private final JdbcClient jdbc;

    StockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Adds or removes items in a single statement. Reading the stock and writing back a new total would
     * lose any sale made in between.
     */
    int change(UUID variantId, int change) {
        return jdbc.sql("""
                        update product_variant set stock = stock + :change
                        where id = :id and stock + :change between 0 and 100000
                        returning stock""")
                .param("change", change)
                .param("id", variantId)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> exists(variantId)
                        ? new ConflictException("Stock must stay between 0 and 100000.")
                        : new NotFoundException("Variant"));
    }

    private boolean exists(UUID variantId) {
        return jdbc.sql("select exists (select 1 from product_variant where id = :id)")
                .param("id", variantId)
                .query(Boolean.class)
                .single();
    }
}
