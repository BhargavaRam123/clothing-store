package com.clothingstore.payments;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** The three Razorpay calls we need. Never call these inside a database transaction: they can be slow. */
@Component
class RazorpayClient {

    private record CreatedOrder(String id) {}

    private record Payments(List<RazorpayPayment> items) {}

    private record Refund(String id) {}

    private final RestClient http;

    RazorpayClient(RazorpayProperties properties) {
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder()
                .requestFactory(requests)
                .baseUrl(properties.baseUrl())
                .defaultHeaders(headers -> headers.setBasicAuth(properties.keyId(), properties.keySecret()))
                .build();
    }

    /** @param receipt our own reference, which Razorpay accepts only once */
    String createOrder(long amountPaise, String receipt) {
        try {
            var order = http.post()
                    .uri("/v1/orders")
                    .body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt))
                    .retrieve()
                    .requiredBody(CreatedOrder.class);
            return order.id();
        } catch (RestClientException | IllegalStateException e) {
            throw new PaymentUnavailableException(e);
        }
    }

    List<RazorpayPayment> payments(String razorpayOrderId) {
        try {
            return http.get()
                    .uri("/v1/orders/{id}/payments", razorpayOrderId)
                    .retrieve()
                    .requiredBody(Payments.class)
                    .items();
        } catch (RestClientException | IllegalStateException e) {
            throw new PaymentUnavailableException(e);
        }
    }

    /** Refunds everything. The key makes repeats safe: Razorpay answers with the first refund again. */
    String refund(String paymentId) {
        try {
            return http.post()
                    .uri("/v1/payments/{id}/refund", paymentId)
                    .header("X-Refund-Idempotency", "refund-" + paymentId)
                    .body(Map.of("speed", "normal"))
                    .retrieve()
                    .requiredBody(Refund.class)
                    .id();
        } catch (RestClientException | IllegalStateException e) {
            throw new PaymentUnavailableException(e);
        }
    }
}
