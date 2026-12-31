package com.clothingstore.orders;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Everything under /api/v1/admin/ needs the admin role; see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/orders")
class AdminOrderController {

    record StatusChange(@NotNull OrderStatus status) {}

    /** {@code next} is the only status the order can be moved to, or empty when nothing is left to do. */
    record AdminOrderView(
            UUID id,
            String number,
            OrderStatus status,
            OrderStatus next,
            long totalPaise,
            Address address,
            Instant createdAt,
            List<Order.Line> lines) {}

    private final OrderService service;
    private final OrderRepository orders;

    AdminOrderController(OrderService service, OrderRepository orders) {
        this.service = service;
        this.orders = orders;
    }

    @GetMapping
    OrderRepository.Page list(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page) {
        return orders.all(status, page, 50);
    }

    @GetMapping("/{id}")
    AdminOrderView order(@PathVariable UUID id) {
        var order = service.findById(id);
        return new AdminOrderView(
                order.id(),
                order.number(),
                order.status(),
                order.status().next().orElse(null),
                order.totalPaise(),
                order.address(),
                order.createdAt(),
                order.lines());
    }

    @PutMapping("/{id}/status")
    AdminOrderView changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusChange change) {
        service.advance(id, change.status());
        return order(id);
    }
}
