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
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SecurityConfig {

    static final String LOGIN_PATH = "/api/v1/auth/login";
    static final String REGISTER_PATH = "/api/v1/auth/register";

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            RateLimiter limiter,
            @Value("${server.servlet.session.cookie.secure}") boolean secureCookies) {
        var csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse(); // Angular has to read this cookie.
        csrfTokens.setCookieCustomizer(cookie -> cookie.secure(secureCookies).sameSite("Lax"));

        return http.authorizeHttpRequests(requests -> requests.dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers("/api/health/**")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET, "/api/v1/auth/session", "/api/v1/products/**", "/api/v1/images/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, REGISTER_PATH)
                        .permitAll()
                        // These only exist in the local profile.
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole(Role.ADMIN.name())
                        // Anything not listed above needs a login, so a forgotten rule fails safe.
                        .anyRequest()
                        .authenticated())
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokens))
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
                .addFilterBefore(new AuthRateLimitFilter(limiter), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /** Hashes carry their algorithm as a prefix, so it can be upgraded later without a password reset. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }
}
