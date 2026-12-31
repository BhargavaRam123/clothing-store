package com.clothingstore.orders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record Order(
        UUID id,
        String number,
        UUID accountId,
        OrderStatus status,
        long totalPaise,
        Address address,
        Instant createdAt,
        Instant expiresAt,
        List<Line> lines) {

    record Line(UUID variantId, String name, String size, String colour, long unitPricePaise, int quantity) {}
}
