package com.clothingstore.auth;

import static com.clothingstore.auth.Browser.PASSWORD;
import static com.clothingstore.auth.Browser.SESSION;
import static com.clothingstore.auth.Browser.newEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.clothingstore.IntegrationTest;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@IntegrationTest
class AuthIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Browser browser;

    @BeforeEach
    void openBrowser() {
        browser = new Browser(mvc);
    }

    @Test
    void customerCanSignUpAndLogIn() {
        var email = newEmail();
        assertThat(browser.register(email)).hasStatus(HttpStatus.CREATED);
        assertThat(browser.login(email.toUpperCase(Locale.ROOT), PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(browser.get("/api/v1/auth/session")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                        {"user": {"fullName": "Asha Rao", "email": "%s", "role": "CUSTOMER"}, "googleLogin": true}""".formatted(
                        email));
    }

    @Test
    void longestAllowedEmailCanLogIn() {
        var email = "a".repeat(64) + "@" + (("b".repeat(60) + ".").repeat(3) + "com").substring(0, 186);
        assertThat(email.length()).isGreaterThan(100);
        assertThat(browser.register(email)).hasStatus(HttpStatus.CREATED);
        assertThat(browser.login(email, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertSignedIn(browser, true);
    }

    @Test
    void signupIgnoresARequestedRole() {
        var email = newEmail();
        assertThat(browser.registerWith("""
                        {"fullName": "Mallory", "email": "%s", "password": "%s", "role": "ADMIN"}""".formatted(email, PASSWORD))).hasStatus(HttpStatus.CREATED);
        assertThat(jdbc.queryForObject("select role from account where email = ?", String.class, email))
                .isEqualTo("CUSTOMER");
    }

    @Test
    void passwordIsStoredOnlyAsAHash() {
        var email = newEmail();
        browser.register(email);
        assertThat(jdbc.queryForObject("select password_hash from account where email = ?", String.class, email))
                .startsWith("{bcrypt}$2a$12$")
                .doesNotContain(PASSWORD);
    }

    @Test
    void simultaneousSignupsWithOneEmailCreateOneAccount() throws Exception {
        var email = newEmail();
        List<Callable<Integer>> signups = IntStream.range(0, 8)
                .mapToObj(i -> new Browser(mvc))
                .map(b -> (Callable<Integer>)
                        () -> b.register(email).getResponse().getStatus())
                .toList();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var statuses =
                    pool.invokeAll(signups).stream().map(f -> f.resultNow()).toList();
            assertThat(statuses).containsOnlyOnce(201).contains(409).containsOnly(201, 409);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "'', a@example.com, long-enough-password, fullName",
        "Asha, not-an-email, long-enough-password, email",
        "Asha, a@example.com, too-short, password",
        "Asha, a@example.com, ééééééééééééééééééééééééééééééééééééé, passwordWithinByteLimit",
    })
    void invalidSignupNamesTheFieldWithoutRepeatingThePassword(
            String name, String email, String password, String field) {
        assertThat(browser.registerWith("""
                        {"fullName": "%s", "email": "%s", "password": "%s"}""".formatted(name, email, password)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyText()
                .contains("\"errors\":{\"" + field + "\"")
                .doesNotContain(password);
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        var email = newEmail();
        browser.register(email);
        var wrongPassword = browser.login(email, "wrong-password");
        var unknownEmail = browser.login(newEmail(), "wrong-password");
        assertThat(wrongPassword).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(unknownEmail).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(wrongPassword.getResponse().getContentAsString())
                .isEqualTo(unknownEmail.getResponse().getContentAsString());
        assertSignedIn(browser, false);
    }

    @Test
    void loggingInAgainReplacesTheSession() {
        var email = signUpAndLogIn(browser);
        var before = browser.cookies.get(SESSION);
        assertThat(browser.login(email, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(browser.cookies.get(SESSION).getValue()).isNotEqualTo(before.getValue());

        var attacker = new Browser(mvc);
        attacker.cookies.put(SESSION, before);
        assertSignedIn(attacker, false);
    }

    @Test
    void logoutEndsTheSessionOnTheServer() {
        signUpAndLogIn(browser);
        var stolen = browser.cookies.get(SESSION);
        assertThat(browser.logout()).hasStatus(HttpStatus.NO_CONTENT);

        var attacker = new Browser(mvc);
        attacker.cookies.put(SESSION, stolen);
        assertSignedIn(attacker, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout"})
    void changesWithoutACsrfTokenAreRefused(String path) {
        assertThat(mvc.post().uri(path)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminAreaIsRefusedToVisitorsAndCustomers() {
        assertThat(browser.get("/api/v1/admin/anything")).hasStatus(HttpStatus.UNAUTHORIZED);
        signUpAndLogIn(browser);
        assertThat(browser.get("/api/v1/admin/anything")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void repeatedLoginsAreBlockedForThatAddressOnly() {
        var email = newEmail();
        browser.register(email);
        for (int i = 0; i < AuthRateLimitFilter.LOGIN_PER_ACCOUNT_AND_IP.limit(); i++) {
            assertThat(browser.login(email, "wrong-password")).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        MvcTestResult blocked = browser.login(email, PASSWORD);
        assertThat(blocked).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(Integer.parseInt(blocked.getResponse().getHeader("Retry-After")))
                .isBetween(1, 900);

        assertThat(new Browser(mvc).login(email, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void massSignupsAreBlockedEvenWithAForgedClientAddress() {
        for (int i = 0; i < AuthRateLimitFilter.REGISTER_PER_IP.limit(); i++) {
            assertThat(browser.registerWith("{}")).hasStatus(HttpStatus.BAD_REQUEST);
        }
        assertThat(browser.send(mvc.post()
                        .uri("/api/v1/auth/register")
                        .header("X-Forwarded-For", "203.0.113.7")
                        .header("Forwarded", "for=203.0.113.7")))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    private static String signUpAndLogIn(Browser browser) {
        var email = newEmail();
        assertThat(browser.register(email)).hasStatus(HttpStatus.CREATED);
        assertThat(browser.login(email, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertSignedIn(browser, true);
        return email;
    }

    private static void assertSignedIn(Browser browser, boolean expected) {
        var user = assertThat(browser.get("/api/v1/auth/session"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.user");
        if (expected) {
            user.isNotNull();
        } else {
            user.isNull();
        }
    }
}
