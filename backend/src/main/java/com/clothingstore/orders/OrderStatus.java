package com.clothingstore.orders;

import java.util.Optional;

enum OrderStatus {
    AWAITING_PAYMENT,
    PAID,
    PACKED,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    EXPIRED;

    /** The step the shop takes next. Orders only move forward, one step at a time. */
    Optional<OrderStatus> next() {
        return switch (this) {
            case PAID -> Optional.of(PACKED);
            case PACKED -> Optional.of(SHIPPED);
            case SHIPPED -> Optional.of(DELIVERED);
            case AWAITING_PAYMENT, DELIVERED, CANCELLED, EXPIRED -> Optional.empty();
        };
    }
}
