package com.clothingstore.auth;

import static com.clothingstore.auth.Browser.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;

import com.clothingstore.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Uses the Google stand-in from dev/google, which signs real tokens and checks PKCE. */
@IntegrationTest
class GoogleLoginIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Browser browser;
    private String email;

    @BeforeEach
    void setUp() {
        browser = new Browser(mvc);
        email = "u" + UUID.randomUUID().toString().replace("-", "") + "@gmail.com";
    }

    @Test
    void aNewPersonGetsACustomerAccountAndComesBackToTheSameOne() throws Exception {
        assertThat(signIn(browser, email, "name=Asha+Rao")).isEqualTo("/login?google=done");
        assertThat(user(browser, "fullName")).isEqualTo("Asha Rao");
        assertThat(user(browser, "email")).isEqualTo(email);
        assertThat(user(browser, "role")).isEqualTo("CUSTOMER");

        var elsewhere = new Browser(mvc);
        assertThat(signIn(elsewhere, email, "")).isEqualTo("/login?google=done");
        assertThat(accounts(email)).isEqualTo(1);
        assertThat(elsewhere.get("/api/v1/admin/products")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void peopleAreRecognisedByTheirPermanentIdEvenAfterChangingTheirEmail() throws Exception {
        var subject = UUID.randomUUID().toString();
        signIn(browser, email, "sub=" + subject);
        var later = new Browser(mvc);
        signIn(later, "new-" + email, "sub=" + subject);
        assertThat(user(later, "email")).isEqualTo(email);
        assertThat(accounts("new-" + email)).isZero();
    }

    @Test
    void whoeverRegisteredTheEmailFirstIsLockedOutWhenItsOwnerArrives() throws Exception {
        var squatter = new Browser(mvc);
        squatter.register(email);
        assertThat(squatter.login(email, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(user(squatter, "email")).isEqualTo(email);

        assertThat(signIn(browser, email, "")).isEqualTo("/login?google=done");
        assertThat(user(browser, "email")).isEqualTo(email);
        assertThat(user(squatter, "email")).isNull();
        assertThat(new Browser(mvc).login(email, PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(accounts(email)).isEqualTo(1);
    }

    @Test
    void adminAccountsAreNeverHandedOver() throws Exception {
        browser.register(email);
        jdbc.update("update account set role = 'ADMIN' where email = ?", email);
        try {
            assertThat(signIn(browser, email, "")).isEqualTo("/login?google=exists");
            assertThat(user(browser, "email")).isNull();
            assertThat(new Browser(mvc).login(email, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        } finally {
            jdbc.update("delete from account where email = ?", email);
        }
    }

    @Test
    void anExistingAccountIsSafeWhenGoogleDoesNotControlTheMailbox() throws Exception {
        var elsewhere = email.replace("gmail.com", "company.example");
        browser.register(elsewhere);
        assertThat(signIn(browser, elsewhere, "")).isEqualTo("/login?google=exists");
        assertThat(new Browser(mvc).login(elsewhere, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        // A company account managed by Google is different: there Google does decide who owns it.
        assertThat(signIn(browser, elsewhere, "hd=company.example")).isEqualTo("/login?google=done");
    }

    @Test
    void anotherGooglePersonCannotTakeAnEmailThatIsAlreadyLinked() throws Exception {
        signIn(browser, email, "sub=first-" + email);
        assertThat(signIn(new Browser(mvc), email, "sub=second-" + email)).isEqualTo("/login?google=exists");
    }

    @Test
    void unverifiedEmailsAreRefused() throws Exception {
        assertThat(signIn(browser, email, "email_verified=false")).isEqualTo("/login?google=unverified");
        assertThat(accounts(email)).isZero();
        assertThat(user(browser, "email")).isNull();
    }

    @Test
    void accountsWithoutAPasswordCannotLogInWithOne() throws Exception {
        signIn(browser, email, "");
        for (var guess : List.of("", " ", PASSWORD)) {
            assertThat(new Browser(mvc).login(email, guess)).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        assertThat(new Browser(mvc).register(email)).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void cancellingReturnsToTheLoginPage() throws Exception {
        assertThat(signIn(browser, email, "error=access_denied")).isEqualTo("/login?google=cancelled");
    }

    @Test
    void aStolenAnswerIsUselessInAnotherBrowser() throws Exception {
        var answer = chooseAccount(start(browser), email, "");
        var attacker = new Browser(mvc);
        assertThat(finish(attacker, answer)).isEqualTo("/login?google=failed");
        assertThat(user(attacker, "email")).isNull();

        assertThat(finish(browser, answer)).isEqualTo("/login?google=done");
        assertThat(finish(new Browser(mvc), answer)).isEqualTo("/login?google=failed"); // Works only once.
    }

    @Test
    void aMadeUpAnswerIsRefused() throws Exception {
        start(browser);
        assertThat(finish(browser, URI.create("http://localhost/api/v1/auth/callback/google?code=x&state=y")))
                .isEqualTo("/login?google=failed");
    }

    @Test
    void loggingInReplacesTheSession() throws Exception {
        var answer = chooseAccount(start(browser), email, "");
        var before = browser.cookies.get(Browser.SESSION).getValue();
        finish(browser, answer);
        assertThat(browser.cookies.get(Browser.SESSION).getValue()).isNotEqualTo(before);
    }

    @Test
    void asksGoogleForNoMoreThanWeNeed() {
        assertThat(start(browser).toString())
                .contains("scope=openid%20email%20profile", "code_challenge_method=S256", "nonce=", "state=")
                .doesNotContain("offline");
    }

    @Test
    void twoTabsAtOnceCreateOneAccount() throws Exception {
        Callable<String> tab = () -> signIn(new Browser(mvc), email, "");
        try (var pool = Executors.newFixedThreadPool(6)) {
            assertThat(pool.invokeAll(List.of(tab, tab, tab, tab, tab, tab)))
                    .allMatch(result -> result.resultNow().equals("/login?google=done"));
        }
        assertThat(accounts(email)).isEqualTo(1);
    }

    @Test
    void startingOverAndOverIsLimited() {
        for (int i = 0; i < AuthRateLimitFilter.GOOGLE_PER_IP.limit(); i++) {
            assertThat(browser.get(GoogleLogin.START_PATH)).hasStatus(HttpStatus.FOUND);
        }
        assertThat(browser.get(GoogleLogin.START_PATH)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void isOffWithoutKeys() {
        var google = "https://accounts.google.com";
        assertThat(new GoogleProperties("id", " ", google, google, google, google).configured())
                .isFalse();
        assertThat(new GoogleProperties("", "secret", google, google, google, google).configured())
                .isFalse();
        var on = new GoogleProperties("id", "secret", google, google, google, google);
        assertThat(on.configured()).isTrue();
        assertThat(on.toString()).doesNotContain("secret");
    }

    // ---- helpers: the three steps a browser goes through

    private String signIn(Browser browser, String email, String extra) throws Exception {
        return finish(browser, chooseAccount(start(browser), email, extra));
    }

    private static URI start(Browser browser) {
        return URI.create(browser.get(GoogleLogin.START_PATH).getResponse().getRedirectedUrl());
    }

    private static URI chooseAccount(URI google, String email, String extra) throws Exception {
        var url = google.toString().replace("/authorize?", "/choose?")
                + "&email=" + URLEncoder.encode(email, StandardCharsets.UTF_8)
                + (extra.isEmpty() ? "" : "&" + extra);
        try (var http = HttpClient.newHttpClient()) {
            var answer = http.send(HttpRequest.newBuilder(URI.create(url)).build(), BodyHandlers.discarding());
            return URI.create(answer.headers().firstValue("Location").orElseThrow());
        }
    }

    private String finish(Browser browser, URI answer) {
        return browser.send(mvc.get().uri(answer)).getResponse().getRedirectedUrl();
    }

    private static String user(Browser browser, String field) throws Exception {
        String session = browser.get("/api/v1/auth/session").getResponse().getContentAsString();
        return JsonPath.read(session, "$.user") == null ? null : JsonPath.read(session, "$.user." + field);
    }

    private int accounts(String email) {
        return jdbc.queryForObject("select count(*) from account where email = ?", Integer.class, email);
    }
}
