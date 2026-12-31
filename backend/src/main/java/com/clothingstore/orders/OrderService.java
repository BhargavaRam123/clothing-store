package com.clothingstore.orders;

import com.clothingstore.catalogue.Stock;
import com.clothingstore.catalogue.StockItem;
import com.clothingstore.orders.Quote.Problem;
import com.clothingstore.shared.ConflictException;
import com.clothingstore.shared.NotFoundException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderService implements Orders {

    /** Stops one person from reserving the whole shop without paying. */
    static final int MAX_UNPAID = 3;

    private final OrderRepository orders;
    private final Stock stock;
    private final OrderProperties properties;
    private final Clock clock;

    OrderService(OrderRepository orders, Stock stock, OrderProperties properties, Clock clock) {
        this.orders = orders;
        this.stock = stock;
        this.properties = properties;
        this.clock = clock;
    }

    /** Prices always come from the catalogue. The browser only says what and how many. */
    Quote quote(List<CartItem> cart) {
        var quantities = quantities(cart);
        var items = itemsById(quantities);
        var lines = quantities.entrySet().stream()
                .map(entry -> quoteLine(entry.getKey(), entry.getValue(), items.get(entry.getKey())))
                .toList();
        long total = lines.stream()
                .filter(line -> line.problem() == null)
                .mapToLong(line -> line.unitPricePaise() * line.quantity())
                .sum();
        var ready = !lines.isEmpty() && lines.stream().allMatch(line -> line.problem() == null);
        return new Quote(lines, total, ready, properties.open(), properties.notice());
    }

    /**
     * Reserves the stock and creates the order together, or does neither.
     *
     * @param expectedTotalPaise what the customer saw; a different total is refused, never charged silently
     */
    @Transactional
    Order place(UUID accountId, UUID idempotencyKey, List<CartItem> cart, Address address, long expectedTotalPaise) {
        orders.lockCustomer(accountId);
        var existing = orders.findByKey(accountId, idempotencyKey);
        if (existing.isPresent()) {
            return existing.get(); // The same click arrived twice.
        }
        if (!properties.open()) {
            throw new ConflictException("Ordering is not open yet.");
        }
        if (orders.countUnpaid(accountId) >= MAX_UNPAID) {
            throw new ConflictException("Please pay for or cancel your other open orders first.");
        }

        // Sorted by ID: if two orders took the same items in opposite order, they could wait forever.
        var quantities = quantities(cart);
        quantities.forEach((variantId, quantity) -> {
            if (!stock.take(variantId, quantity)) {
                throw new ConflictException("Something in your cart has just sold out. Please check your cart.");
            }
        });
        var items = itemsById(quantities);
        if (items.size() != quantities.size()) {
            throw new ConflictException("Something in your cart is no longer available. Please check your cart.");
        }
        var lines = quantities.entrySet().stream()
                .map(entry -> orderLine(items.get(entry.getKey()), entry.getValue()))
                .toList();
        long total = lines.stream()
                .mapToLong(line -> line.unitPricePaise() * line.quantity())
                .sum();
        if (total != expectedTotalPaise) {
            throw new ConflictException("A price has changed. Please check your cart and try again.");
        }

        var now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        var order = new Order(
                UUID.randomUUID(),
                OrderNumbers.next(),
                accountId,
                OrderStatus.AWAITING_PAYMENT,
                total,
                address,
                now,
                now.plus(properties.hold()),
                lines);
        orders.insert(order, idempotencyKey);
        return order;
    }

    @Transactional
    void cancel(UUID accountId, String number) {
        var order = findOwn(accountId, number);
        if (!release(order, OrderStatus.CANCELLED)) {
            throw new ConflictException("This order can no longer be cancelled.");
        }
    }

    /** Returns false if the order was paid, cancelled or expired in the meantime. */
    @Transactional
    boolean expire(UUID id) {
        return orders.findById(id)
                .map(order -> release(order, OrderStatus.EXPIRED))
                .orElse(false);
    }

    @Transactional
    void advance(UUID id, OrderStatus to) {
        var order = findById(id);
        var allowed = order.status().next().filter(to::equals).isPresent();
        if (!allowed || !orders.move(id, order.status(), to)) {
            throw new ConflictException("This order has changed. Reload it and try again.");
        }
    }

    @Override
    public PayableOrder findPayable(UUID accountId, String number) {
        var order = findOwn(accountId, number);
        return new PayableOrder(
                order.id(),
                order.number(),
                order.totalPaise(),
                order.status() == OrderStatus.AWAITING_PAYMENT,
                order.expiresAt(),
                order.address().recipient(),
                order.address().phone());
    }

    @Override
    @Transactional
    public boolean confirmPaid(UUID orderId) {
        if (orders.move(orderId, OrderStatus.AWAITING_PAYMENT, OrderStatus.PAID)) {
            return true;
        }
        // The money came after the order expired. The customer still wants the items, so try again.
        return orders.move(orderId, OrderStatus.EXPIRED, OrderStatus.PAID) && takeAgain(orderId);
    }

    /** Reserves everything once more, or puts the order back to expired if something has sold out. */
    private boolean takeAgain(UUID orderId) {
        var taken = new ArrayList<Order.Line>();
        for (var line : sorted(findById(orderId))) {
            if (!stock.take(line.variantId(), line.quantity())) {
                taken.forEach(done -> stock.putBack(done.variantId(), done.quantity()));
                orders.move(orderId, OrderStatus.PAID, OrderStatus.EXPIRED);
                return false;
            }
            taken.add(line);
        }
        return true;
    }

    private static List<Order.Line> sorted(Order order) {
        return order.lines().stream()
                .sorted(Comparator.comparing(Order.Line::variantId))
                .toList();
    }

    Order findOwn(UUID accountId, String number) {
        return orders.findOwn(accountId, number).orElseThrow(() -> new NotFoundException("Order"));
    }

    Order findById(UUID id) {
        return orders.findById(id).orElseThrow(() -> new NotFoundException("Order"));
    }

    /** Only the request that changes the status returns the stock, so it can never be returned twice. */
    private boolean release(Order order, OrderStatus to) {
        if (!orders.move(order.id(), OrderStatus.AWAITING_PAYMENT, to)) {
            return false;
        }
        sorted(order).forEach(line -> stock.putBack(line.variantId(), line.quantity()));
        return true;
    }

    /** One entry per item, sorted by ID. The same item listed twice is added together. */
    private static Map<UUID, Integer> quantities(List<CartItem> cart) {
        var quantities = new TreeMap<UUID, Integer>();
        cart.forEach(item -> quantities.merge(item.variantId(), item.quantity(), Integer::sum));
        if (quantities.values().stream().anyMatch(quantity -> quantity > CartItem.MAX_QUANTITY)) {
            throw new ConflictException("You can order at most " + CartItem.MAX_QUANTITY + " of each item.");
        }
        return quantities;
    }

    private Map<UUID, StockItem> itemsById(Map<UUID, Integer> quantities) {
        return stock.find(quantities.keySet()).stream()
                .collect(Collectors.toMap(StockItem::variantId, Function.identity()));
    }

    private static Quote.Line quoteLine(UUID variantId, int quantity, StockItem item) {
        if (item == null) {
            return new Quote.Line(variantId, quantity, null, null, null, null, null, 0, 0, Problem.UNAVAILABLE);
        }
        Problem problem = null;
        if (item.stock() == 0) {
            problem = Problem.SOLD_OUT;
        } else if (item.stock() < quantity) {
            problem = Problem.NOT_ENOUGH;
        }
        return new Quote.Line(
                variantId,
                quantity,
                item.slug(),
                item.name(),
                item.size(),
                item.colour(),
                item.imageUrl(),
                item.pricePaise(),
                Math.min(item.stock(), CartItem.MAX_QUANTITY),
                problem);
    }

    private static Order.Line orderLine(StockItem item, int quantity) {
        return new Order.Line(item.variantId(), item.name(), item.size(), item.colour(), item.pricePaise(), quantity);
    }
}
