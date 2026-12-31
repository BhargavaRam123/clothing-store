package com.clothingstore.orders;

import static com.clothingstore.CsrfToken.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.clothingstore.IntegrationTest;
import com.clothingstore.auth.SignedIn;
import com.clothingstore.catalogue.Stock;
import com.clothingstore.shared.ConflictException;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@IntegrationTest
class OrdersIT {

    private static final String ORDERS = "/api/v1/orders";
    private static final String ADMIN = "/api/v1/admin/orders";
    private static final long PRICE = 149_900;

    /** Stands in for the auth module's own user class, which other modules cannot see. */
    static final class Customer extends User implements SignedIn {

        private static final long serialVersionUID = 1L;
        private final UUID id;

        Customer(UUID id) {
            super(id + "@example.com", "unused", AuthorityUtils.createAuthorityList("ROLE_CUSTOMER"));
            this.id = id;
        }

        @Override
        public UUID getId() {
            return id;
        }
    }

    record Item(UUID variant, int quantity) {}

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private ExpiredOrders expiredOrders;

    @Autowired
    private Stock stock;

    private Customer asha;

    @BeforeEach
    void setUp() {
        clean();
        asha = customer();
    }

    @AfterEach
    void clean() {
        jdbc.update("delete from order_line");
        jdbc.update("delete from customer_order");
        jdbc.update("delete from product_image");
        jdbc.update("delete from product_variant");
        jdbc.update("delete from product");
        jdbc.update("delete from account where email like '%@orders.test'");
    }

    // ---- cart

    @Test
    void anybodyCanPriceACartAndPricesComeFromTheShop() {
        var shirt = variant("Shirt", PRICE, 5);
        var jeans = variant("Jeans", 199_950, 5);
        var quote = quote(new Item(shirt, 2), new Item(jeans, 1));
        assertThat(quote).hasStatusOk();
        assertThat(this.<Integer>read(quote, "$.totalPaise")).isEqualTo(499_750);
        assertThat(this.<Boolean>read(quote, "$.ready")).isTrue();
        assertThat(this.<Boolean>read(quote, "$.orderingOpen")).isTrue();
    }

    @Test
    void aCartExplainsWhatCannotBeBought() {
        var fine = variant("Fine", PRICE, 5);
        var soldOut = variant("Sold out", PRICE, 0);
        var few = variant("Few", PRICE, 2);
        var archived = variant("Archived", PRICE, 5);
        jdbc.update("update product set status = 'ARCHIVED' where name = 'Archived'");

        var quote = quote(
                new Item(fine, 1),
                new Item(soldOut, 1),
                new Item(few, 3),
                new Item(archived, 1),
                new Item(UUID.randomUUID(), 1));
        assertThat(problem(quote, fine)).isNull();
        assertThat(problem(quote, soldOut)).isEqualTo("SOLD_OUT");
        assertThat(problem(quote, few)).isEqualTo("NOT_ENOUGH");
        assertThat(problem(quote, archived)).isEqualTo("UNAVAILABLE");
        assertThat(this.<List<String>>read(quote, "$.lines[?(@.problem == 'UNAVAILABLE')].problem"))
                .hasSize(2);
        assertThat(this.<Boolean>read(quote, "$.ready")).isFalse();
        assertThat(this.<Integer>read(quote, "$.totalPaise")).isEqualTo((int) PRICE);
    }

    @Test
    void anEmptyCartIsNotReady() {
        assertThat(this.<Boolean>read(quote(), "$.ready")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 11})
    void impossibleQuantitiesAreRefused(int quantity) {
        var shirt = variant("Shirt", PRICE, 50);
        assertThat(quote(new Item(shirt, quantity))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(place(asha, PRICE * quantity, new Item(shirt, quantity))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void listingAnItemTwiceDoesNotGetAroundTheLimit() {
        var shirt = variant("Shirt", PRICE, 50);
        assertThat(place(asha, PRICE * 12, new Item(shirt, 6), new Item(shirt, 6)))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(stockOf(shirt)).isEqualTo(50);
    }

    @Test
    void theVeryLastItemsAndExactlyTheLimitCanBeBought() {
        var last = variant("Last", PRICE, 2);
        assertThat(this.<Boolean>read(quote(new Item(last, 2)), "$.ready")).isTrue();
        assertThat(place(asha, PRICE * 2, new Item(last, 2))).hasStatus(HttpStatus.CREATED);
        assertThat(stockOf(last)).isZero();

        var plenty = variant("Plenty", PRICE, 50);
        assertThat(place(asha, PRICE * 10, new Item(plenty, 5), new Item(plenty, 5)))
                .hasStatus(HttpStatus.CREATED);
    }

    // ---- placing an order

    @Test
    void anOrderReservesStockAndKeepsThePriceThatWasAgreed() {
        var shirt = variant("Shirt", PRICE, 5);
        var placed = place(asha, PRICE * 2, new Item(shirt, 2));
        assertThat(placed).hasStatus(HttpStatus.CREATED);
        assertThat(stockOf(shirt)).isEqualTo(3);

        jdbc.update("update product set price_paise = 999900, name = 'Renamed'");
        var order = get(asha, ORDERS + "/" + number(placed));
        assertThat(this.<String>read(order, "$.status")).isEqualTo("AWAITING_PAYMENT");
        assertThat(this.<Integer>read(order, "$.totalPaise")).isEqualTo((int) (PRICE * 2));
        assertThat(this.<String>read(order, "$.lines[0].name")).isEqualTo("Shirt");
        assertThat(this.<String>read(order, "$.address.city")).isEqualTo("Bengaluru");
        assertThat(this.<Integer>read(get(asha, ORDERS), "$.items[0].items")).isEqualTo(2);
    }

    @Test
    void manyBuyersCannotBuyMoreThanThereIs() throws Exception {
        var shirt = variant("Last shirts", PRICE, 5);
        var statuses = atOnce(IntStream.range(0, 30)
                .mapToObj(i -> customer())
                .map(buyer -> (Callable<Integer>) () -> status(place(buyer, PRICE, new Item(shirt, 1))))
                .toList());
        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses.stream().filter(status -> status == 201)).hasSize(5);
        assertThat(stockOf(shirt)).isZero();
        assertThat(jdbc.queryForObject("select sum(quantity) from order_line", Integer.class))
                .isEqualTo(5);
    }

    @Test
    void clickingManyTimesCreatesOneOrder() throws Exception {
        var shirt = variant("Shirt", PRICE, 5);
        var key = UUID.randomUUID();
        Callable<String> click = () -> number(place(asha, key, PRICE, new Item(shirt, 1)));
        var numbers = atOnce(IntStream.range(0, 8).mapToObj(i -> click).toList());
        assertThat(numbers.stream().distinct()).hasSize(1);
        assertThat(stockOf(shirt)).isEqualTo(4);
    }

    @Test
    void ordersThatShareItemsNeverBlockEachOtherForever() throws Exception {
        var first = variant("First", PRICE, 100);
        var second = variant("Second", PRICE, 100);
        List<Callable<Integer>> buyers = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            var buyer = customer();
            var cart = i % 2 == 0
                    ? new Item[] {new Item(first, 1), new Item(second, 1)}
                    : new Item[] {new Item(second, 1), new Item(first, 1)};
            buyers.add(() -> status(place(buyer, PRICE * 2, cart)));
        }
        assertThat(atOnce(buyers)).containsOnly(201);
        assertThat(stockOf(first)).isEqualTo(70);
        assertThat(stockOf(second)).isEqualTo(70);
    }

    @Test
    void ifOneItemIsSoldOutNothingIsReserved() {
        var shirt = variant("Shirt", PRICE, 5);
        var soldOut = variant("Sold out", PRICE, 0);
        assertThat(place(asha, PRICE * 2, new Item(shirt, 1), new Item(soldOut, 1)))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(stockOf(shirt)).isEqualTo(5);
        assertThat(this.<Integer>read(get(asha, ORDERS), "$.totalItems")).isZero();
    }

    @Test
    void aTotalThatIsNotOursIsRefused() {
        var shirt = variant("Shirt", PRICE, 5);
        assertThat(place(asha, 100, new Item(shirt, 1)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyText()
                .contains("price has changed");
        assertThat(stockOf(shirt)).isEqualTo(5);
    }

    @Test
    void archivedProductsCannotBeOrdered() {
        var shirt = variant("Shirt", PRICE, 5);
        jdbc.update("update product set status = 'ARCHIVED'");
        assertThat(place(asha, PRICE, new Item(shirt, 1))).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void onePersonCannotReserveTheWholeShop() {
        var shirt = variant("Shirt", PRICE, 50);
        for (int i = 0; i < OrderService.MAX_UNPAID; i++) {
            assertThat(place(asha, PRICE, new Item(shirt, 1))).hasStatus(HttpStatus.CREATED);
        }
        assertThat(place(asha, PRICE, new Item(shirt, 1))).hasStatus(HttpStatus.CONFLICT);
        assertThat(place(customer(), PRICE, new Item(shirt, 1))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void nothingCanBeOrderedWhileOrderingIsClosed() {
        var shirt = variant("Shirt", PRICE, 5);
        var closed =
                new OrderService(orders, stock, new OrderProperties(false, Duration.ofMinutes(15)), Clock.systemUTC());
        var cart = List.of(new CartItem(shirt, 1));
        var address = new Address("A", "9876543210", "1", "", "B", "Goa", "403001");
        assertThatThrownBy(() -> closed.place(asha.getId(), UUID.randomUUID(), cart, address, PRICE))
                .isInstanceOf(ConflictException.class);
        assertThat(closed.quote(cart).orderingOpen()).isFalse();
        assertThat(stockOf(shirt)).isEqualTo(5);
    }

    @ParameterizedTest
    @CsvSource({
        "phone, 12345, address.phone",
        "phone, 5876543210, address.phone",
        "pincode, 012345, address.pincode",
        "pincode, 5600, address.pincode",
        "city, ' ', address.city",
        "line1, '', address.line1",
    })
    void invalidAddressesNameTheField(String field, String value, String expected) {
        var shirt = variant("Shirt", PRICE, 5);
        var body = checkout(UUID.randomUUID(), PRICE, new Item(shirt, 1))
                .replaceFirst("\"" + field + "\": \"[^\"]*\"", "\"" + field + "\": \"" + value + "\"");
        assertThat(send(asha, HttpMethod.POST, ORDERS, body))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyText()
                .contains("\"" + expected + "\"");
        assertThat(stockOf(shirt)).isEqualTo(5);
    }

    // ---- whose order it is

    @Test
    void ordersArePrivate() {
        var shirt = variant("Shirt", PRICE, 5);
        var path = ORDERS + "/" + number(place(asha, PRICE, new Item(shirt, 1)));
        var stranger = customer();
        assertThat(get(stranger, path)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send(stranger, HttpMethod.POST, path + "/cancel", "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(this.<Integer>read(get(stranger, ORDERS), "$.totalItems")).isZero();
        assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.post().uri(ORDERS).with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(stockOf(shirt)).isEqualTo(4);
    }

    // ---- cancelling and expiring

    @Test
    void cancellingManyTimesReturnsTheStockOnce() throws Exception {
        var shirt = variant("Shirt", PRICE, 5);
        var path = ORDERS + "/" + number(place(asha, PRICE * 2, new Item(shirt, 2))) + "/cancel";
        Callable<Integer> cancel = () -> status(send(asha, HttpMethod.POST, path, ""));
        assertThat(atOnce(IntStream.range(0, 8).mapToObj(i -> cancel).toList()))
                .containsOnlyOnce(200)
                .containsOnly(200, 409);
        assertThat(stockOf(shirt)).isEqualTo(5);
    }

    @Test
    void abandonedOrdersGiveTheirStockBackEvenWhenSeveralServersClean() throws Exception {
        var shirt = variant("Shirt", PRICE, 9);
        var abandoned = number(place(asha, PRICE * 2, new Item(shirt, 2)));
        var paid = number(place(asha, PRICE * 3, new Item(shirt, 3)));
        jdbc.update("update customer_order set status = 'PAID' where number = ?", paid);
        jdbc.update("update customer_order set expires_at = now() - interval '1 second'");
        place(asha, PRICE, new Item(shirt, 1)); // Still has time left.

        Callable<Long> clean = expiredOrders::release;
        assertThat(atOnce(List.of(clean, clean, clean, clean)))
                .containsOnlyOnce(1L)
                .containsOnly(0L, 1L);
        assertThat(expiredOrders.release()).isZero();

        assertThat(stockOf(shirt)).isEqualTo(5);
        assertThat(this.<String>read(get(asha, ORDERS + "/" + abandoned), "$.status"))
                .isEqualTo("EXPIRED");
        assertThat(this.<String>read(get(asha, ORDERS + "/" + paid), "$.status"))
                .isEqualTo("PAID");
    }

    @Test
    void stockComesBackEvenIfTheProductWasArchived() {
        var shirt = variant("Shirt", PRICE, 5);
        var number = number(place(asha, PRICE, new Item(shirt, 1)));
        jdbc.update("update product set status = 'ARCHIVED'");
        assertThat(send(asha, HttpMethod.POST, ORDERS + "/" + number + "/cancel", ""))
                .hasStatusOk();
        assertThat(stockOf(shirt)).isEqualTo(5);
    }

    @Test
    void cancellingReturnsEveryItemAndShowsTheResult() {
        var shirt = variant("Shirt", PRICE, 5);
        var jeans = variant("Jeans", PRICE, 5);
        var number = number(place(asha, PRICE * 3, new Item(shirt, 1), new Item(jeans, 2)));
        var cancelled = send(asha, HttpMethod.POST, ORDERS + "/" + number + "/cancel", "");
        assertThat(this.<String>read(cancelled, "$.status")).isEqualTo("CANCELLED");
        assertThat(stockOf(shirt)).isEqualTo(5);
        assertThat(stockOf(jeans)).isEqualTo(5);
    }

    @Test
    void customersSeeHowLongTheirItemsAreHeld() {
        var placed = place(asha, PRICE, new Item(variant("Shirt", PRICE, 5), 1));
        var order = get(asha, ORDERS + "/" + number(placed));
        var created = Instant.parse(this.<String>read(order, "$.createdAt"));
        assertThat(created).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
        assertThat(Instant.parse(this.<String>read(order, "$.expiresAt")))
                .isEqualTo(created.plus(15, ChronoUnit.MINUTES));
    }

    // ---- admin

    @Test
    void ordersAreListedNewestFirstInPages() {
        var shirt = variant("Shirt", PRICE, 5);
        List<String> newestFirst = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            jdbc.update("update customer_order set created_at = created_at - interval '1 hour'");
            newestFirst.addFirst(number(place(asha, PRICE, new Item(shirt, 1))));
        }
        assertThat(orders.all(null, 0, 2).items())
                .extracting(OrderRepository.Summary::number)
                .containsExactlyElementsOf(newestFirst.subList(0, 2));
        assertThat(orders.all(null, 1, 2).items())
                .extracting(OrderRepository.Summary::number)
                .containsExactly(newestFirst.getLast());
    }

    @Test
    void adminsMoveOrdersForwardOneStepAtATime() {
        var number = number(place(asha, PRICE, new Item(variant("Shirt", PRICE, 5), 1)));
        var id = jdbc.queryForObject("select id from customer_order where number = ?", UUID.class, number);
        assertThat(advance(id, "PAID")).hasStatus(HttpStatus.CONFLICT); // Only a real payment can do this.

        jdbc.update("update customer_order set status = 'PAID'");
        assertThat(this.<List<String>>read(admin(ADMIN + "?status=PAID"), "$.items[*].number"))
                .containsExactly(number);
        assertThat(this.<String>read(admin(ADMIN + "/" + id), "$.next")).isEqualTo("PACKED");
        assertThat(advance(id, "DELIVERED")).hasStatus(HttpStatus.CONFLICT);
        for (var step : List.of("PACKED", "SHIPPED", "DELIVERED")) {
            assertThat(this.<String>read(advance(id, step), "$.status")).isEqualTo(step);
        }
        assertThat(this.<String>read(admin(ADMIN + "/" + id), "$.next")).isNull();
        assertThat(this.<Integer>read(admin(ADMIN + "?status=PAID"), "$.totalItems"))
                .isZero();
        assertThat(send(asha, HttpMethod.POST, ORDERS + "/" + number + "/cancel", ""))
                .hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void unknownOrdersAreNotFound() {
        assertThat(admin(ADMIN + "/" + UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(asha, ORDERS + "/CS-NOTHERE2")).hasStatus(HttpStatus.NOT_FOUND);
    }

    // ---- helpers

    private Customer customer() {
        var id = UUID.randomUUID();
        jdbc.update(
                "insert into account (id, email, full_name, password_hash, role) values (?, ?, 'Test', 'x', 'CUSTOMER')",
                id,
                id + "@orders.test");
        return new Customer(id);
    }

    private UUID variant(String name, long price, int stock) {
        var product = UUID.randomUUID();
        var variant = UUID.randomUUID();
        jdbc.update("""
                insert into product (id, slug, name, description, category, price_paise, status, version)
                values (?, ?, ?, 'x', 'SHIRTS', ?, 'ACTIVE', 0)""", product, product.toString(), name, price);
        jdbc.update(
                "insert into product_variant (id, product_id, size, colour, stock) values (?, ?, 'M', 'Blue', ?)",
                variant,
                product,
                stock);
        return variant;
    }

    private int stockOf(UUID variant) {
        return jdbc.queryForObject("select stock from product_variant where id = ?", Integer.class, variant);
    }

    private static String items(Item... items) {
        return List.of(items).stream()
                .map(item -> "{\"variantId\": \"%s\", \"quantity\": %d}".formatted(item.variant(), item.quantity()))
                .toList()
                .toString();
    }

    private static String checkout(UUID key, long total, Item... items) {
        return """
                {"idempotencyKey": "%s", "expectedTotalPaise": %d, "items": %s, "address": {
                  "recipient": "Asha Rao", "phone": "9876543210", "line1": "12 MG Road", "line2": "",
                  "city": "Bengaluru", "state": "Karnataka", "pincode": "560001"}}""".formatted(key, total, items(items));
    }

    private MvcTestResult quote(Item... items) {
        return mvc.post()
                .uri("/api/v1/cart/quote")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\": " + items(items) + "}")
                .exchange();
    }

    private MvcTestResult place(Customer customer, long total, Item... items) {
        return place(customer, UUID.randomUUID(), total, items);
    }

    private MvcTestResult place(Customer customer, UUID key, long total, Item... items) {
        return send(customer, HttpMethod.POST, ORDERS, checkout(key, total, items));
    }

    private MvcTestResult send(Customer customer, HttpMethod method, String path, String body) {
        return mvc.method(method)
                .uri(path)
                .with(csrf())
                .with(user(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private MvcTestResult get(Customer customer, String path) {
        return mvc.get().uri(path).with(user(customer)).exchange();
    }

    private MvcTestResult admin(String path) {
        return mvc.get().uri(path).with(user("admin").roles("ADMIN")).exchange();
    }

    private MvcTestResult advance(UUID id, String status) {
        return mvc.put()
                .uri(ADMIN + "/" + id + "/status")
                .with(csrf())
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\": \"" + status + "\"}")
                .exchange();
    }

    private String problem(MvcTestResult quote, UUID variant) {
        List<String> problems = read(quote, "$.lines[?(@.variantId == '" + variant + "')].problem");
        return problems.getFirst();
    }

    private String number(MvcTestResult placed) {
        assertThat(placed).hasStatus(HttpStatus.CREATED);
        return read(placed, "$.number");
    }

    private static int status(MvcTestResult result) {
        return result.getResponse().getStatus();
    }

    private static <T> List<T> atOnce(List<Callable<T>> actions) throws InterruptedException {
        try (var pool = Executors.newFixedThreadPool(actions.size())) {
            return pool.invokeAll(actions).stream()
                    .map(result -> result.resultNow())
                    .toList();
        }
    }

    private <T> T read(MvcTestResult result, String path) {
        try {
            return JsonPath.read(result.getResponse().getContentAsString(), path);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
