package com.clothingstore.auth;

import jakarta.servlet.DispatcherType;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SecurityConfig {

    static final String LOGIN_PATH = "/api/v1/auth/login";
    static final String REGISTER_PATH = "/api/v1/auth/register";

    /**
     * Scripts may only come from our own files and the payment provider, so injected ones do not run.
     * Angular needs inline styles.
     */
    static String contentSecurityPolicy(String paymentOrigins) {
        var policy = "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
                + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";
        if (paymentOrigins.isBlank()) {
            return policy;
        }
        return policy
                + "; script-src 'self' %1$s; connect-src 'self' %1$s; frame-src %1$s".formatted(paymentOrigins.strip());
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            RateLimiter limiter,
            GoogleLogin google,
            @Value("${server.servlet.session.cookie.secure}") boolean secureCookies,
            @Value("${store.security.client-ip-header}") String clientIpHeader,
            @Value("${store.security.payment-origins}") String paymentOrigins) {
        var csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse(); // Angular has to read this cookie.
        csrfTokens.setCookieCustomizer(cookie -> cookie.secure(secureCookies).sameSite("Lax"));

        google.addTo(http);
        return http.authorizeHttpRequests(requests -> requests.dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers("/api/health/**")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET, "/api/v1/auth/session", "/api/v1/products/**", "/api/v1/images/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, REGISTER_PATH, "/api/v1/cart/quote", "/api/v1/webhooks/*")
                        .permitAll()
                        // These only exist in the local profile.
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole(Role.ADMIN.name())
                        // Any other API address needs a login, so a forgotten rule fails safe.
                        .requestMatchers("/api/**")
                        .authenticated()
                        // The rest is the site itself: public files, readable only.
                        .requestMatchers(HttpMethod.GET, "/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/**")
                        .permitAll()
                        .anyRequest()
                        .denyAll())
                .headers(headers -> headers.contentSecurityPolicy(
                                csp -> csp.policyDirectives(contentSecurityPolicy(paymentOrigins)))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .csrf(csrf -> csrf.spa()
                        .csrfTokenRepository(csrfTokens)
                        // Not called by browsers; every message must carry a valid signature instead.
                        .ignoringRequestMatchers("/api/v1/webhooks/*"))
                .requestCache(RequestCacheConfigurer::disable)
                .formLogin(login -> login.loginProcessingUrl(LOGIN_PATH)
                        .usernameParameter("email")
                        .successHandler((request, response, user) -> response.setStatus(204))
                        .failureHandler((request, response, e) ->
                                Problems.write(response, HttpStatus.UNAUTHORIZED, "Email or password is incorrect.")))
                .logout(logout -> logout.logoutUrl("/api/v1/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, e) ->
                                Problems.write(response, HttpStatus.UNAUTHORIZED, "Please sign in."))
                        .accessDeniedHandler((request, response, e) ->
                                Problems.write(response, HttpStatus.FORBIDDEN, "You are not allowed to do this.")))
                // Before anything that logs in or out, but after the CSRF check.
                .addFilterBefore(new AuthRateLimitFilter(limiter, clientIpHeader), LogoutFilter.class)
                .build();
    }

    /** Hashes carry their algorithm as a prefix, so it can be upgraded later without a password reset. */
    @Bean
    PasswordEncoder passwordEncoder(@Value("${store.security.password-cost}") int cost) {
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(cost)));
    }
}
