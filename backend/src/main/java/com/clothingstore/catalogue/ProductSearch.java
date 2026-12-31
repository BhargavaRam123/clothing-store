package com.clothingstore.catalogue;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/** Product lists. Each page takes two queries, however many products it shows. */
@Repository
class ProductSearch {

    record Page<T>(List<T> items, int page, int pageSize, long totalItems) {}

    record Card(
            String slug,
            String name,
            Category category,
            long pricePaise,
            String imageUrl,
            String imageAlt,
            boolean inStock) {}

    record AdminRow(UUID id, String name, Category category, long pricePaise, ProductStatus status, long stock) {}

    record Filters(List<Category> categories, List<String> sizes, List<String> colours) {}

    record Query(String text, Category category, String size, String colour) {}

    private static final String FIRST_IMAGE = """
            left join lateral (
                select file_id, alt_text from product_image i
                where i.product_id = p.id order by position, id limit 1
            ) image on true
            """;

    private static final String SHOP_WHERE = """
            where p.status = 'ACTIVE'
              and (cast(:category as text) is null or p.category = :category)
              and (cast(:text as text) is null or p.search @@ websearch_to_tsquery('english', :text))
              and ((cast(:size as text) is null and cast(:colour as text) is null) or exists (
                    select 1 from product_variant v
                    where v.product_id = p.id and v.stock > 0
                      and (cast(:size as text) is null or v.size = upper(:size))
                      and (cast(:colour as text) is null or lower(v.colour) = lower(:colour))))
            """;

    private static final String ADMIN_WHERE = """
            where (cast(:status as text) is null or p.status = :status)
              and (cast(:text as text) is null or p.search @@ websearch_to_tsquery('english', :text))
            """;

    private static final String NEWEST_FIRST = " order by p.created_at desc, p.id limit :limit offset :offset";

    private final JdbcClient jdbc;

    ProductSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Page<Card> shop(Query query, int page, int pageSize) {
        var items = page(bind("""
                        select p.slug, p.name, p.category, p.price_paise, image.file_id, image.alt_text,
                               exists (select 1 from product_variant v
                                       where v.product_id = p.id and v.stock > 0) as in_stock
                        from product p
                        """ + FIRST_IMAGE + SHOP_WHERE + NEWEST_FIRST, query), page, pageSize)
                .query((row, i) -> new Card(
                        row.getString("slug"),
                        row.getString("name"),
                        Category.valueOf(row.getString("category")),
                        row.getLong("price_paise"),
                        ImageController.url(row.getObject("file_id", UUID.class)),
                        row.getString("alt_text"),
                        row.getBoolean("in_stock")))
                .list();
        var total = bind("select count(*) from product p " + SHOP_WHERE, query)
                .query(Long.class)
                .single();
        return new Page<>(items, page, pageSize, total);
    }

    Page<AdminRow> admin(String text, ProductStatus status, int page, int pageSize) {
        var items = page(bindAdmin("""
                        select p.id, p.name, p.category, p.price_paise, p.status,
                               (select coalesce(sum(v.stock), 0) from product_variant v
                                where v.product_id = p.id) as stock
                        from product p
                        """ + ADMIN_WHERE + NEWEST_FIRST, text, status), page, pageSize)
                .query((row, i) -> new AdminRow(
                        row.getObject("id", UUID.class),
                        row.getString("name"),
                        Category.valueOf(row.getString("category")),
                        row.getLong("price_paise"),
                        ProductStatus.valueOf(row.getString("status")),
                        row.getLong("stock")))
                .list();
        var total = bindAdmin("select count(*) from product p " + ADMIN_WHERE, text, status)
                .query(Long.class)
                .single();
        return new Page<>(items, page, pageSize, total);
    }

    /** Categories with something to see, and the sizes and colours that can be bought right now. */
    Filters filters() {
        var categories = jdbc
                .sql("select distinct category from product where status = 'ACTIVE'")
                .query((row, i) -> Category.valueOf(row.getString("category")))
                .stream()
                .sorted()
                .toList();
        return new Filters(
                categories,
                available("v.size").stream().sorted(SizeOrder.NATURAL).toList(),
                available("initcap(v.colour)"));
    }

    private List<String> available(String column) {
        return jdbc.sql("select distinct " + column
                        + " as value from product_variant v join product p on p.id = v.product_id"
                        + " where p.status = 'ACTIVE' and v.stock > 0 order by value")
                .query(String.class)
                .list();
    }

    private StatementSpec bind(String sql, Query query) {
        return jdbc.sql(sql)
                .param("text", query.text())
                .param(
                        "category",
                        query.category() == null ? null : query.category().name())
                .param("size", query.size())
                .param("colour", query.colour());
    }

    private StatementSpec bindAdmin(String sql, String text, ProductStatus status) {
        return jdbc.sql(sql).param("text", text).param("status", status == null ? null : status.name());
    }

    private static StatementSpec page(StatementSpec statement, int page, int pageSize) {
        return statement.param("limit", pageSize).param("offset", page * pageSize);
    }
}
