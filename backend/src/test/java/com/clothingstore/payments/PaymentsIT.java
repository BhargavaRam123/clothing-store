package com.clothingstore.payments;

import static com.clothingstore.CsrfToken.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.clothingstore.IntegrationTest;
import com.clothingstore.TestShop;
import com.clothingstore.TestShop.Customer;
import com.clothingstore.orders.Orders;
import com.clothingstore.shared.ConflictException;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.client.RestClient;

/** Uses the Razorpay stand-in from dev/razorpay, which follows the documented API. */
@IntegrationTest
class PaymentsIT {

    private static final long PRICE = 149_900;

    private record Paid(String razorpay_payment_id, String razorpay_order_id, String razorpay_signature) {}

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PaymentJobs jobs;

    @Autowired
    private Orders orders;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private RazorpayClient razorpay;

    @Autowired
    private Settlement settlement;

    @Autowired
    private RazorpayProperties properties;

    private TestShop shop;
    private RestClient standIn;
    private Customer asha;
    private UUID shirt;
    private String number;

    @BeforeEach
    void placeAnOrder() {
        shop = new TestShop(jdbc);
        shop.clear();
        standIn = RestClient.create(properties.baseUrl());
        failNext(0);
        asha = shop.customer();
        shirt = shop.variant("Shirt", PRICE, 5);
        number = order(asha);
    }

    // ---- the normal way

    @Test
    void payingInTheBrowserPaysTheOrder() {
        var checkout = start();
        assertThat(checkout).hasStatusOk();
        assertThat(this.<Integer>read(checkout, "$.amountPaise")).isEqualTo((int) PRICE);
        assertThat(this.<Integer>read(checkout, "$.secondsLeft")).isBetween(800, 900);
        assertThat(checkout).bodyText().doesNotContain(properties.keySecret());
        assertThat(state()).isEqualTo("UNPAID");

        var paid = pay(razorpayOrder(checkout), Map.of());
        assertThat(this.<String>read(confirm(paid), "$.state")).isEqualTo("PAID");
        assertThat(orderStatus()).isEqualTo("PAID");
        assertThat(shop.stockOf(shirt)).isEqualTo(4);
        assertThat(start()).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void openingThePaymentWindowManyTimesUsesOneRazorpayOrder() throws Exception {
        Callable<String> open = () -> razorpayOrder(start());
        assertThat(atOnce(open, 8).stream().distinct()).hasSize(1);
        assertThat(razorpayOrder(start())).isEqualTo(razorpayOrder(start()));
    }

    @Test
    void aFailedAttemptCanBeTriedAgain() {
        var razorpayOrder = razorpayOrder(start());
        var failed = pay(razorpayOrder, Map.of("outcome", "failed"));
        assertThat(webhook("e1", failed, "failed", PRICE)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(state()).isEqualTo("UNPAID");

        var paid = pay(razorpayOrder, Map.of());
        assertThat(webhook("e2", paid, "captured", PRICE)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(state()).isEqualTo("PAID");
    }

    @Test
    void moneyThatIsOnlyPromisedDoesNotCount() {
        var promised = pay(razorpayOrder(start()), Map.of("outcome", "authorized"));
        assertThat(this.<String>read(confirm(promised), "$.state")).isEqualTo("UNPAID");
        assertThat(orderStatus()).isEqualTo("AWAITING_PAYMENT");
    }

    // ---- forgery

    @Test
    void theBrowserCannotClaimAPaymentWithoutAValidSignature() {
        var paid = pay(razorpayOrder(start()), Map.of());
        var forged = new Paid(paid.razorpay_payment_id(), paid.razorpay_order_id(), "0".repeat(64));
        assertThat(confirm(forged)).hasStatus(HttpStatus.CONFLICT);
        assertThat(orderStatus()).isEqualTo("AWAITING_PAYMENT");
    }

    @Test
    void aPaymentForAnotherOrderCannotBeReused() {
        var paid = pay(razorpayOrder(start()), Map.of());
        var cheap = number;
        number = order(asha);
        start();
        assertThat(confirm(paid)).hasStatus(HttpStatus.CONFLICT);
        assertThat(orderStatus()).isEqualTo("AWAITING_PAYMENT");
        number = cheap;
        assertThat(confirm(paid)).hasStatusOk();
    }

    @Test
    void forgedOrChangedMessagesAreRefused() {
        var paid = pay(razorpayOrder(start()), Map.of());
        var body = event(paid, "captured", PRICE);
        var signature = sign(body);
        assertThat(post("e1", null, body)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("e1", "0".repeat(64), body)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("e1", signature, body + " ")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post(null, signature, body)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("x".repeat(101), signature, body)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(orderStatus()).isEqualTo("AWAITING_PAYMENT");
        assertThat(post("e1", signature, body)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(orderStatus()).isEqualTo("PAID");
    }

    @Test
    void messagesThatMakeNoSenseAreHarmless() {
        assertThat(post("e1", sign("not json"), "not json")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("e2", sign("{}"), "{}")).hasStatus(HttpStatus.NO_CONTENT);
        var huge = " ".repeat(RazorpayWebhook.MAX_BYTES + 1);
        assertThat(post("e3", sign(huge), huge)).hasStatus(HttpStatus.CONTENT_TOO_LARGE);
        var unknown = event(new Paid("pay_x", "order_unknown", ""), "captured", PRICE);
        assertThat(post("e4", sign(unknown), unknown)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("payment")).isZero();
    }

    @Test
    void paymentsArePrivate() {
        var paid = pay(razorpayOrder(start()), Map.of());
        var stranger = shop.customer();
        assertThat(send(stranger, "", null)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send(stranger, "/confirm", confirmation(paid))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri(path()).with(user(stranger))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri(path())).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // ---- repeated, late and lost messages

    @Test
    void theSamePaymentCountsOnceHoweverOftenWeHearAboutIt() throws Exception {
        var paid = pay(razorpayOrder(start()), Map.of());
        assertThat(webhook("same", paid, "captured", PRICE)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(webhook("same", paid, "captured", PRICE)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(webhook("resent by hand", paid, "captured", PRICE)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(confirm(paid)).hasStatusOk();
        assertThat(count("payment")).isEqualTo(1);
        assertThat(state()).isEqualTo("PAID");
        assertThat(shop.stockOf(shirt)).isEqualTo(4);
    }

    @Test
    void browserAndMessagesMayArriveTogether() throws Exception {
        var paid = pay(razorpayOrder(start()), Map.of());
        var turn = new AtomicInteger();
        Callable<Integer> arrive = () -> {
            int i = turn.incrementAndGet();
            var result = i % 2 == 0 ? confirm(paid) : webhook("event-" + i, paid, "captured", PRICE);
            return result.getResponse().getStatus();
        };
        assertThat(atOnce(arrive, 8)).containsOnly(200, 204);
        assertThat(count("payment")).isEqualTo(1);
        assertThat(orderStatus()).isEqualTo("PAID");
    }

    @Test
    void aLostMessageIsFoundByAskingRazorpay() {
        pay(razorpayOrder(start()), Map.of());
        jobs.findMissedPayments();
        assertThat(state()).isEqualTo("UNPAID"); // Checked too recently.
        jdbc.update("update payment_order set checked_at = now() - interval '4 minutes'");
        jobs.run();
        assertThat(state()).isEqualTo("PAID");
    }

    @Test
    void payingJustAfterTheOrderExpiredStillWorksIfTheItemsAreThere() {
        var razorpayOrder = razorpayOrder(start());
        expire();
        assertThat(shop.stockOf(shirt)).isEqualTo(5);
        webhook("e1", pay(razorpayOrder, Map.of()), "captured", PRICE);
        assertThat(state()).isEqualTo("PAID");
        assertThat(orderStatus()).isEqualTo("PAID");
        assertThat(shop.stockOf(shirt)).isEqualTo(4);
    }

    // ---- money that has to go back

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void ifAnItemIsGoneTheMoneyGoesBackAndTheOtherItemStaysOnSale(boolean firstIsGone) {
        // Items are reserved in the order of their IDs, so check both: gone at once, and gone after a success.
        var items = Stream.of(shop.variant("Socks", PRICE, 1), shop.variant("Jeans", PRICE, 1))
                .sorted()
                .toList();
        var gone = items.get(firstIsGone ? 0 : 1);
        var other = items.get(firstIsGone ? 1 : 0);
        number = order(asha, gone, other);
        var razorpayOrder = razorpayOrder(start());
        expire();
        jdbc.update("update product_variant set stock = 0 where id = ?", gone);

        var paid = pay(razorpayOrder, Map.of());
        webhook("e1", paid, "captured", PRICE * 2);
        assertThat(state()).isEqualTo("REFUNDING");
        assertThat(orderStatus()).isEqualTo("EXPIRED");
        assertThat(shop.stockOf(gone)).isZero();
        assertThat(shop.stockOf(other)).isEqualTo(1);

        jobs.run();
        assertThat(state()).isEqualTo("REFUNDED");
        assertThat(refunds(paid)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select refund_id from payment", String.class))
                .startsWith("rfnd_");
    }

    @Test
    void payingForACancelledOrderIsRefunded() {
        var razorpayOrder = razorpayOrder(start());
        assertThat(mvc.post()
                        .uri("/api/v1/orders/" + number + "/cancel")
                        .with(csrf())
                        .with(user(asha)))
                .hasStatusOk();
        webhook("e1", pay(razorpayOrder, Map.of()), "captured", PRICE);
        assertThat(state()).isEqualTo("REFUNDING");
        assertThat(orderStatus()).isEqualTo("CANCELLED");
        assertThat(shop.stockOf(shirt)).isEqualTo(5);
    }

    @Test
    void payingTwiceRefundsTheSecondPayment() {
        var razorpayOrder = razorpayOrder(start());
        var first = pay(razorpayOrder, Map.of());
        var second = pay(razorpayOrder, Map.of());
        webhook("e1", first, "captured", PRICE);
        webhook("e2", second, "captured", PRICE);
        jobs.sendRefunds();
        assertThat(state()).isEqualTo("PAID");
        assertThat(refunds(first)).isZero();
        assertThat(refunds(second)).isEqualTo(1);
    }

    @Test
    void aWrongAmountDoesNotPayTheOrder() {
        var paid = pay(razorpayOrder(start()), Map.of("amount", 100));
        webhook("e1", paid, "captured", 100);
        assertThat(state()).isEqualTo("REFUNDING");
        assertThat(orderStatus()).isEqualTo("AWAITING_PAYMENT");
    }

    // ---- when Razorpay has problems

    @Test
    void anOutageIsExplainedAndCanBeRetried() {
        failNext(1);
        assertThat(start()).hasStatus(HttpStatus.SERVICE_UNAVAILABLE).bodyText().contains("try again in a few minutes");
        assertThat(start()).hasStatusOk();
    }

    @Test
    void refundsAreRetriedAndNeverSentTwice() {
        var razorpayOrder = razorpayOrder(start());
        var paid = pay(razorpayOrder, Map.of("amount", 100));
        webhook("e1", paid, "captured", 100);
        failNext(1);
        jobs.sendRefunds();
        assertThat(state()).isEqualTo("REFUNDING");

        // The refund reaches Razorpay, but we never hear back.
        razorpay.refund(paid.razorpay_payment_id());
        jobs.sendRefunds();
        assertThat(state()).isEqualTo("REFUNDED");
        assertThat(refunds(paid)).isEqualTo(1);
    }

    @Test
    void oneBrokenCheckDoesNotStopTheOthers() {
        var first = razorpayOrder(start());
        number = order(asha);
        var second = razorpayOrder(start());
        pay(first, Map.of());
        pay(second, Map.of());
        jdbc.update("update payment_order set checked_at = now() - interval '4 minutes'");
        failNext(1);
        jobs.findMissedPayments();
        assertThat(count("payment")).isEqualTo(1);
    }

    // ---- switched off

    @Test
    void nothingCanBePaidWithoutKeys() {
        var off =
                new RazorpayProperties("", "", "", URI.create("http://localhost:1"), URI.create("http://localhost:1"));
        var closed = new PaymentService(orders, payments, razorpay, settlement, off, Clock.systemUTC());
        assertThatThrownBy(() -> closed.start(asha.getId(), number)).isInstanceOf(ConflictException.class);
        assertThat(closed.state(asha.getId(), number)).isEqualTo(PaymentService.State.CLOSED);
        assertThat(new RazorpayProperties("id", "secret", " ", off.baseUrl(), off.checkoutScript()).configured())
                .isFalse();
        assertThat(properties.toString()).doesNotContain(properties.keySecret(), properties.webhookSecret());
    }

    @Test
    void confirmingBeforeStartingIsRefused() {
        assertThat(send(asha, "/confirm", confirmation(new Paid("pay_1", "order_1", "x"))))
                .hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void oldMessagesAreForgotten() {
        jdbc.update(
                "insert into webhook_event (id, received_at) values ('old', now() - interval '8 days'), ('new', now())");
        jobs.forgetOldEvents();
        assertThat(jdbc.queryForList("select id from webhook_event", String.class))
                .containsExactly("new");
    }

    // ---- helpers

    private String order(Customer customer, UUID... variants) {
        var items = List.of(variants.length == 0 ? new UUID[] {shirt} : variants).stream()
                .map(variant -> "{\"variantId\": \"%s\", \"quantity\": 1}".formatted(variant))
                .toList();
        var body = """
                {"idempotencyKey": "%s", "expectedTotalPaise": %d, "items": %s, "address": {
                  "recipient": "Asha Rao", "phone": "9876543210", "line1": "12 MG Road", "line2": "",
                  "city": "Bengaluru", "state": "Karnataka", "pincode": "560001"}}""".formatted(UUID.randomUUID(), PRICE * items.size(), items);
        var result = mvc.post()
                .uri("/api/v1/orders")
                .with(csrf())
                .with(user(customer))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return read(result, "$.number");
    }

    /** What the regular clean-up does with an abandoned order. */
    private void expire() {
        jdbc.update("""
                update product_variant v set stock = v.stock + l.quantity
                from order_line l join customer_order o on o.id = l.order_id
                where l.variant_id = v.id and o.number = ?""", number);
        jdbc.update("update customer_order set status = 'EXPIRED' where number = ?", number);
    }

    private String path() {
        return "/api/v1/orders/" + number + "/payment";
    }

    private MvcTestResult start() {
        return send(asha, "", null);
    }

    private MvcTestResult confirm(Paid paid) {
        return send(asha, "/confirm", confirmation(paid));
    }

    private static String confirmation(Paid paid) {
        return "{\"paymentId\": \"%s\", \"signature\": \"%s\"}"
                .formatted(paid.razorpay_payment_id(), paid.razorpay_signature());
    }

    private MvcTestResult send(Customer customer, String action, String body) {
        var request = mvc.post().uri(path() + action).with(csrf()).with(user(customer));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    private String razorpayOrder(MvcTestResult checkout) {
        assertThat(checkout).hasStatusOk();
        return read(checkout, "$.razorpayOrderId");
    }

    private String state() {
        return read(mvc.get().uri(path()).with(user(asha)).exchange(), "$.state");
    }

    private String orderStatus() {
        return jdbc.queryForObject("select status from customer_order where number = ?", String.class, number);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private Paid pay(String razorpayOrder, Map<String, Object> options) {
        var body = new HashMap<>(options);
        body.put("orderId", razorpayOrder);
        body.put("webhook", false);
        return standIn.post().uri("/stand-in/pay").body(body).retrieve().body(Paid.class);
    }

    private void failNext(int times) {
        standIn.post()
                .uri("/stand-in/fail")
                .body(Map.of("times", times))
                .retrieve()
                .toBodilessEntity();
    }

    private long refunds(Paid paid) {
        List<String> refunded =
                JsonPath.read(standIn.get().uri("/stand-in/refunds").retrieve().body(String.class), "$[*].payment_id");
        return refunded.stream().filter(paid.razorpay_payment_id()::equals).count();
    }

    private static String event(Paid paid, String status, long amount) {
        return """
                {"entity": "event", "event": "payment.%1$s", "contains": ["payment"], "payload": {"payment": {"entity": {
                  "id": "%2$s", "entity": "payment", "amount": %4$d, "currency": "INR", "status": "%1$s",
                  "order_id": "%3$s", "method": "upi"}}}, "created_at": 1767175200}""".formatted(status, paid.razorpay_payment_id(), paid.razorpay_order_id(), amount);
    }

    private String sign(String body) {
        return Signatures.sign(properties.webhookSecret(), body.getBytes(StandardCharsets.UTF_8));
    }

    private MvcTestResult webhook(String eventId, Paid paid, String status, long amount) {
        var body = event(paid, status, amount);
        return post(eventId, sign(body), body);
    }

    /** Without a CSRF token or login, like the real thing. */
    private MvcTestResult post(String eventId, String signature, String body) {
        var request = mvc.post()
                .uri("/api/v1/webhooks/razorpay")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (signature != null) {
            request.header("X-Razorpay-Signature", signature);
        }
        if (eventId != null) {
            request.header("x-razorpay-event-id", eventId);
        }
        return request.exchange();
    }

    private static <T> List<T> atOnce(Callable<T> action, int times) throws InterruptedException {
        try (var pool = Executors.newFixedThreadPool(times)) {
            return pool
                    .invokeAll(IntStream.range(0, times).mapToObj(i -> action).toList())
                    .stream()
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
