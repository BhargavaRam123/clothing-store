package com.clothingstore.catalogue;

import com.clothingstore.shared.ConflictException;
import com.clothingstore.shared.NotFoundException;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class StockRepository implements Stock {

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

    @Override
    public List<StockItem> find(Collection<UUID> variantIds) {
        if (variantIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        select v.id, p.slug, p.name, v.size, v.colour, p.price_paise, v.stock,
                               (select i.file_id from product_image i where i.product_id = p.id
                                order by i.position, i.id limit 1) as file_id
                        from product_variant v join product p on p.id = v.product_id
                        where v.id in (:ids) and p.status = 'ACTIVE'""")
                .param("ids", variantIds)
                .query((row, i) -> new StockItem(
                        row.getObject("id", UUID.class),
                        row.getString("slug"),
                        row.getString("name"),
                        row.getString("size"),
                        row.getString("colour"),
                        ImageController.url(row.getObject("file_id", UUID.class)),
                        row.getLong("price_paise"),
                        row.getInt("stock")))
                .list();
    }

    /** The check and the change are one statement, so two buyers can never both get the last item. */
    @Override
    public boolean take(UUID variantId, int quantity) {
        return jdbc.sql("""
                        update product_variant v set stock = v.stock - :quantity
                        from product p
                        where v.id = :id and v.stock >= :quantity and p.id = v.product_id and p.status = 'ACTIVE'""").param("quantity", quantity).param("id", variantId).update() == 1;
    }

    @Override
    public void putBack(UUID variantId, int quantity) {
        jdbc.sql("update product_variant set stock = least(stock + :quantity, 100000) where id = :id")
                .param("quantity", quantity)
                .param("id", variantId)
                .update();
    }

    private boolean exists(UUID variantId) {
        return jdbc.sql("select exists (select 1 from product_variant where id = :id)")
                .param("id", variantId)
                .query(Boolean.class)
                .single();
    }
}
