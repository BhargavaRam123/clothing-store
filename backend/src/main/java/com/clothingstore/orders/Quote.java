package com.clothingstore.orders;

import java.util.List;
import java.util.UUID;

/** What a cart costs right now. {@code ready} is false while any line has a problem. */
record Quote(List<Line> lines, long totalPaise, boolean ready, boolean orderingOpen) {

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
