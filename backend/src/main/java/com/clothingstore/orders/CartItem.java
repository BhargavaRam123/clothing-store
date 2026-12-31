package com.clothingstore.orders;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

record CartItem(
        @NotNull UUID variantId,
        @NotNull @Min(1) @Max(CartItem.MAX_QUANTITY) Integer quantity) {

    static final int MAX_QUANTITY = 10;
    static final int MAX_LINES = 20;
}
