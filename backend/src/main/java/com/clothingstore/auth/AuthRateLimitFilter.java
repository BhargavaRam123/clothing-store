package com.clothingstore.auth;

import com.clothingstore.auth.RateLimiter.Rule;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/** Slows down password guessing and mass signups. */
class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);

    // The per-IP limit is generous because Indian mobile networks put many customers behind one address.
    // The per-account limit is high enough that a stranger cannot easily lock somebody out.
    static final Rule LOGIN_PER_ACCOUNT_AND_IP = new Rule("login-account-ip", 10, LOGIN_WINDOW);
    static final Rule LOGIN_PER_ACCOUNT = new Rule("login-account", 50, LOGIN_WINDOW);
    static final Rule LOGIN_PER_IP = new Rule("login-ip", 100, LOGIN_WINDOW);
    static final Rule REGISTER_PER_IP = new Rule("register-ip", 20, Duration.ofHours(1));

    static final Rule GOOGLE_PER_IP = new Rule("google-ip", 60, LOGIN_WINDOW);

    private static final RequestMatcher LOGIN = post(SecurityConfig.LOGIN_PATH);
    private static final RequestMatcher REGISTER = post(SecurityConfig.REGISTER_PATH);
    private static final RequestMatcher GOOGLE =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, GoogleLogin.START_PATH);

    private final RateLimiter limiter;
    private final String clientIpHeader;

    AuthRateLimitFilter(RateLimiter limiter, String clientIpHeader) {
        this.limiter = limiter;
        this.clientIpHeader = clientIpHeader;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var wait = requiredWait(request);
        if (wait.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(wait.get().toSeconds()));
        Problems.write(response, HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please try again later.");
    }

    private Optional<Duration> requiredWait(HttpServletRequest request) {
        var ip = clientIp(request);
        if (REGISTER.matches(request)) {
            return limiter.attempt(REGISTER_PER_IP, ip);
        }
        if (GOOGLE.matches(request)) {
            return limiter.attempt(GOOGLE_PER_IP, ip); // Every start saves a session.
        }
        if (!LOGIN.matches(request)) {
            return Optional.empty();
        }
        var email = AccountService.normalize(Objects.requireNonNullElse(request.getParameter("email"), ""));
        // Lazy and in this order: attempts already refused for one IP do not use up the account's limit.
        return Stream.<Supplier<Optional<Duration>>>of(
                        () -> limiter.attempt(LOGIN_PER_IP, ip),
                        () -> limiter.attempt(LOGIN_PER_ACCOUNT_AND_IP, email + "|" + ip),
                        () -> limiter.attempt(LOGIN_PER_ACCOUNT, email))
                .map(Supplier::get)
                .flatMap(Optional::stream)
                .findFirst();
    }

    /** Behind a proxy every connection comes from the proxy, so the visitor's address is in a header. */
    private String clientIp(HttpServletRequest request) {
        var fromProxy = clientIpHeader.isBlank() ? null : request.getHeader(clientIpHeader);
        return fromProxy == null ? request.getRemoteAddr() : fromProxy;
    }

    private static RequestMatcher post(String path) {
        return PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path);
    }
}
