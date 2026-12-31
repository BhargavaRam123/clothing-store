package com.clothingstore.payments;

import java.net.URI;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Payments are off until all three secrets are set. */
@ConfigurationProperties("store.payments.razorpay")
record RazorpayProperties(
        @DefaultValue("") String keyId,
        @DefaultValue("") String keySecret,
        @DefaultValue("") String webhookSecret,
        @DefaultValue("https://api.razorpay.com") URI baseUrl,

        @DefaultValue("https://checkout.razorpay.com/v1/checkout.js")
        URI checkoutScript) {

    boolean configured() {
        return Stream.of(keyId, keySecret, webhookSecret).noneMatch(String::isBlank);
    }

    @Override
    public String toString() {
        return "RazorpayProperties[configured=" + configured() + ", baseUrl=" + baseUrl + "]";
    }
}
