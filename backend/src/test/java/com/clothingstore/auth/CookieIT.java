package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.clothingstore.IntegrationTest;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Uses a real server and real HTTP, because the simulated one does not apply cookie settings. */
@IntegrationTest
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class CookieIT {

    @LocalServerPort
    private int port;

    @Autowired
    private AccountService accounts;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void cookiesAreLockedDown() throws Exception {
        var email = Browser.newEmail();
        accounts.registerCustomer(new RegisterRequest("Asha Rao", email, Browser.PASSWORD));

        var visit = send(HttpRequest.newBuilder(uri("/api/v1/auth/session")));
        var csrf = attributes(visit, "XSRF-TOKEN=");
        assertThat(csrf).contains("Secure", "SameSite=Lax", "Path=/").doesNotContain("HttpOnly");

        var token = csrf.getFirst().substring("XSRF-TOKEN=".length());
        var login = send(HttpRequest.newBuilder(uri("/api/v1/auth/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .POST(BodyPublishers.ofString("email=" + encode(email) + "&password=" + encode(Browser.PASSWORD))));

        assertThat(login.statusCode()).isEqualTo(204);
        // Browsers accept a __Host- cookie only if it is Secure, has Path=/ and has no Domain.
        assertThat(attributes(login, "__Host-session="))
                .contains("Secure", "HttpOnly", "SameSite=Lax", "Path=/")
                .noneMatch(attribute -> attribute.startsWith("Domain"));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static List<String> attributes(HttpResponse<String> response, String cookiePrefix) {
        var cookie = response.headers().allValues("Set-Cookie").stream()
                .filter(header -> header.startsWith(cookiePrefix))
                .findFirst()
                .orElseThrow();
        return Arrays.stream(cookie.split(";")).map(String::strip).toList();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
