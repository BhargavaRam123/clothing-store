package com.clothingstore.orders;

import java.time.Instant;
import java.util.UUID;

/** What the payment side needs to know about an order. */
public record PayableOrder(
        UUID id,
        String number,
        long totalPaise,
        boolean awaitingPayment,
        Instant expiresAt,
        String recipient,
        String phone) {}
