package com.clothingstore.orders;

import java.util.List;
import java.util.UUID;

/**
 * What a cart costs right now.
 *
 * @param ready false while any line has a problem
 * @param notice something every customer must know before ordering, or empty
 */
record Quote(List<Line> lines, long totalPaise, boolean ready, boolean orderingOpen, String notice) {

    enum Problem {
        UNAVAILABLE,
        SOLD_OUT,
        NOT_ENOUGH
    }

    /** Everything about the product is empty when it is no longer in the shop. */
    record Line(
            UUID variantId,
            int quantity,
            String slug,
            String name,
            String size,
            String colour,
            String imageUrl,
            long unitPricePaise,
            int maxQuantity,
            Problem problem) {}
}
