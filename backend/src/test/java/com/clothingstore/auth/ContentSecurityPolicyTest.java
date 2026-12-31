package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContentSecurityPolicyTest {

    @Test
    void allowsOnlyOurselvesWhilePaymentsAreOff() {
        assertThat(SecurityConfig.contentSecurityPolicy("")).doesNotContain("script-src", "http");
    }

    @Test
    void letsInOnlyThePaymentWindowWhenPaymentsAreOn() {
        assertThat(SecurityConfig.contentSecurityPolicy(" https://pay.example "))
                .contains(
                        "script-src 'self' https://pay.example;",
                        "connect-src 'self' https://pay.example;",
                        "frame-src https://pay.example",
                        "default-src 'self';")
                .doesNotContain("unsafe-eval", "*");
    }
}
