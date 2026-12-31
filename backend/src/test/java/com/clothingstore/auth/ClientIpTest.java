package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ClientIpTest {

    @ParameterizedTest
    @CsvSource({
        "'',               203.0.113.7, 10.0.0.1", // no trusted proxy: ignore what the visitor claims
        "CF-Connecting-IP, 203.0.113.7, 203.0.113.7",
        "CF-Connecting-IP, ,            10.0.0.1", // the health check does not come through the proxy
    })
    void usesTheProxyHeaderOnlyWhenConfigured(String trustedHeader, String headerValue, String expected)
            throws Exception {
        RateLimiter limiter = mock();
        when(limiter.attempt(any(), any())).thenReturn(Optional.empty());
        var request = new MockHttpServletRequest("POST", SecurityConfig.REGISTER_PATH);
        request.setRemoteAddr("10.0.0.1");
        if (headerValue != null) {
            request.addHeader("CF-Connecting-IP", headerValue);
        }
        var chain = new MockFilterChain();

        new AuthRateLimitFilter(limiter, trustedHeader).doFilter(request, new MockHttpServletResponse(), chain);

        verify(limiter).attempt(any(), eq(expected));
        assertThat(chain.getRequest()).isNotNull();
    }
}
