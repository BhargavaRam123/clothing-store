package com.clothingstore.auth;

import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Keeps cookies and echoes the CSRF cookie as a header, the way a real browser with our site does. */
class Browser {

    // The simulated server ignores server.servlet.session settings; CookieIT checks the real cookie.
    static final String SESSION = "SESSION";
    static final String CSRF = "XSRF-TOKEN";
    static final String PASSWORD = "correct+horse&battery=staple;%20";

    final Map<String, Cookie> cookies = new LinkedHashMap<>();
    private final MockMvcTester mvc;
    private final String ip;

    Browser(MockMvcTester mvc) {
        this(mvc, randomIp());
    }

    Browser(MockMvcTester mvc, String ip) {
        this.mvc = mvc;
        this.ip = ip;
        get("/api/v1/auth/session");
    }

    static String randomIp() {
        var random = ThreadLocalRandom.current();
        return "10.%d.%d.%d".formatted(random.nextInt(256), random.nextInt(256), random.nextInt(256));
    }

    static String newEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    MvcTestResult get(String path) {
        return send(mvc.get().uri(path));
    }

    MvcTestResult register(String email) {
        return registerWith("""
                {"fullName": "Asha Rao", "email": "%s", "password": "%s"}""".formatted(email, PASSWORD));
    }

    MvcTestResult registerWith(String json) {
        return send(mvc.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    MvcTestResult login(String email, String password) {
        return send(mvc.post().uri("/api/v1/auth/login").param("email", email).param("password", password));
    }

    MvcTestResult logout() {
        return send(mvc.post().uri("/api/v1/auth/logout"));
    }

    MvcTestResult send(MockMvcTester.MockMvcRequestBuilder request) {
        request.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        if (!cookies.isEmpty()) {
            request.cookie(cookies.values().toArray(Cookie[]::new));
        }
        if (cookies.containsKey(CSRF)) {
            request.header("X-XSRF-TOKEN", cookies.get(CSRF).getValue());
        }
        var result = request.exchange();
        for (var cookie : result.getResponse().getCookies()) {
            if (cookie.getMaxAge() == 0) {
                cookies.remove(cookie.getName());
            } else {
                cookies.put(cookie.getName(), cookie);
            }
        }
        return result;
    }
}
