package com.clothingstore.orders;

import com.clothingstore.auth.SignedIn;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Quotes are for everybody; orders need a login and only ever show the customer's own. */
@RestController
class OrderController {

    record Cart(@NotNull @Size(max = CartItem.MAX_LINES) List<@NotNull @Valid CartItem> items) {}

    record Checkout(
            @NotNull UUID idempotencyKey,
            @NotEmpty @Size(max = CartItem.MAX_LINES) List<@NotNull @Valid CartItem> items,
            @NotNull @Valid Address address,
            @NotNull Long expectedTotalPaise) {}

    record OrderView(
            String number,
            OrderStatus status,
            long totalPaise,
            Address address,
            Instant createdAt,
            Instant expiresAt,
            List<Order.Line> lines) {

        static OrderView of(Order order) {
            return new OrderView(
                    order.number(),
                    order.status(),
                    order.totalPaise(),
                    order.address(),
                    order.createdAt(),
                    order.expiresAt(),
                    order.lines());
        }
    }

    private final OrderService service;
    private final OrderRepository orders;

    OrderController(OrderService service, OrderRepository orders) {
        this.service = service;
        this.orders = orders;
    }

    @PostMapping("/api/v1/cart/quote")
    Quote quote(@Valid @RequestBody Cart cart) {
        return service.quote(cart.items());
    }

    @PostMapping("/api/v1/orders")
    @ResponseStatus(HttpStatus.CREATED)
    OrderView place(@AuthenticationPrincipal SignedIn customer, @Valid @RequestBody Checkout checkout) {
        return OrderView.of(service.place(
                customer.getId(),
                checkout.idempotencyKey(),
                checkout.items(),
                checkout.address(),
                checkout.expectedTotalPaise()));
    }

    @GetMapping("/api/v1/orders")
    OrderRepository.Page list(
            @AuthenticationPrincipal SignedIn customer, @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page) {
        return orders.ofCustomer(customer.getId(), page, 20);
    }

    @GetMapping("/api/v1/orders/{number}")
    OrderView order(@AuthenticationPrincipal SignedIn customer, @PathVariable @Size(max = 12) String number) {
        return OrderView.of(service.findOwn(customer.getId(), number));
    }

    @PostMapping("/api/v1/orders/{number}/cancel")
    OrderView cancel(@AuthenticationPrincipal SignedIn customer, @PathVariable @Size(max = 12) String number) {
        service.cancel(customer.getId(), number);
        return OrderView.of(service.findOwn(customer.getId(), number));
    }
}
