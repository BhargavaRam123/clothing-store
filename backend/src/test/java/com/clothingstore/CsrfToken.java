package com.clothingstore;

import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Sends a matching CSRF cookie and header, as our site does. Spring's own csrf() helper replaces the token
 * storage inside the shared application, which breaks every later test that relies on the real cookie.
 */
public final class CsrfToken {

    private static final String TOKEN = "0a1b2c3d-test-token";

    private CsrfToken() {}

    public static RequestPostProcessor csrf() {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", TOKEN));
            request.addHeader("X-XSRF-TOKEN", TOKEN);
            return request;
        };
    }
}
