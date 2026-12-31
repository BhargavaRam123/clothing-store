package com.clothingstore.catalogue;

import java.util.UUID;

/** One size and colour that can be bought, with its current price and stock. */
public record StockItem(
        UUID variantId,
        String slug,
        String name,
        String size,
        String colour,
        String imageUrl,
        long pricePaise,
        int stock) {}
