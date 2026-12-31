package com.clothingstore.payments;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Where Razorpay tells us about payments. Anybody can call this address, so nothing is believed, or even
 * read, before the signature is checked.
 */
@RestController
class RazorpayWebhook {

    static final int MAX_BYTES = 256 * 1024;

    private final Settlement settlement;
    private final RazorpayProperties properties;
    private final JsonMapper json;

    RazorpayWebhook(Settlement settlement, RazorpayProperties properties, JsonMapper json) {
        this.settlement = settlement;
        this.properties = properties;
        this.json = json;
    }

    /** Razorpay repeats a message for 24 hours until it gets a 2xx answer, so errors here are retried. */
    @PostMapping("/api/v1/webhooks/razorpay")
    ResponseEntity<Void> receive(
            HttpServletRequest request,
            @RequestHeader(name = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(name = "x-razorpay-event-id", required = false) String eventId)
            throws IOException {
        // The exact bytes: parsing and rewriting the JSON would change them and break the signature.
        var body = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) {
            return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).build();
        }
        if (!properties.configured() || !Signatures.matches(properties.webhookSecret(), body, signature)) {
            return ResponseEntity.badRequest().build();
        }
        if (eventId == null || eventId.isBlank() || eventId.length() > 100) {
            return ResponseEntity.badRequest().build();
        }
        try {
            var payment = json.readTree(body).at("/payload/payment/entity");
            if (payment.isObject()) {
                settlement.settleEvent(eventId, json.treeToValue(payment, RazorpayPayment.class));
            }
        } catch (JacksonException e) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.noContent().build();
    }
}
