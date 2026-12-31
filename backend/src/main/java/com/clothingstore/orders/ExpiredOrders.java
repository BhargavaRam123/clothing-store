package com.clothingstore.orders;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Puts stock from abandoned orders back on sale. Safe to run on several servers at once. */
@Component
class ExpiredOrders {

    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(ExpiredOrders.class);

    private final OrderRepository orders;
    private final OrderService service;
    private final Clock clock;

    ExpiredOrders(OrderRepository orders, OrderService service, Clock clock) {
        this.orders = orders;
        this.service = service;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    long release() {
        // Each order is its own transaction, so one failure does not hold up the others.
        long released = orders.findExpired(clock.instant(), BATCH).stream()
                .filter(this::tryExpire)
                .count();
        if (released > 0) {
            log.info("Expired {} unpaid orders and returned their stock", released);
        }
        return released;
    }

    private boolean tryExpire(UUID id) {
        try {
            return service.expire(id);
        } catch (RuntimeException e) {
            log.error("Could not expire order {}; will try again", id, e);
            return false;
        }
    }
}
