package com.clothingstore.auth;

import com.clothingstore.auth.GoogleAccounts.Refused;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

/**
 * "Continue with Google". Spring Security does the protocol work and checks Google's signature; this class
 * connects it to our accounts and turns the result into the same session a password login gives.
 */
@Component
@EnableConfigurationProperties(GoogleProperties.class)
class GoogleLogin {

    static final String START_PATH = "/api/v1/auth/oauth/google";

    private static final Logger log = LoggerFactory.getLogger(GoogleLogin.class);

    /** Carries our own account through Spring's Google handling. */
    static final class GoogleUser extends DefaultOidcUser {

        private static final long serialVersionUID = 1L;
        private final StoreUser account;

        GoogleUser(StoreUser account, OidcIdToken idToken) {
            super(account.getAuthorities(), idToken);
            this.account = account;
        }

        @Override
        public boolean equals(Object other) {
            return super.equals(other) && other instanceof GoogleUser user && account.equals(user.account);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
        }
    }

    /** We only want to know who somebody is, so Google's access tokens are thrown away at once. */
    private static final class NoTokens implements OAuth2AuthorizedClientRepository {

        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(
                String registration, Authentication principal, HttpServletRequest request) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(
                OAuth2AuthorizedClient client,
                Authentication principal,
                HttpServletRequest request,
                HttpServletResponse response) {
            // Deliberately not kept.
        }

        @Override
        public void removeAuthorizedClient(
                String registration,
                Authentication principal,
                HttpServletRequest request,
                HttpServletResponse response) {
            // Nothing is kept, so there is nothing to remove.
        }
    }

    private final GoogleProperties properties;
    private final GoogleAccounts accounts;
    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    GoogleLogin(GoogleProperties properties, GoogleAccounts accounts) {
        this.properties = properties;
        this.accounts = accounts;
    }

    boolean enabled() {
        return properties.configured();
    }

    void addTo(HttpSecurity http) {
        if (!enabled()) {
            return;
        }
        var registrations = new InMemoryClientRegistrationRepository(registration());
        var requests = new DefaultOAuth2AuthorizationRequestResolver(registrations, "/api/v1/auth/oauth");
        requests.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce()
                .andThen(request ->
                        request.additionalParameters(parameters -> parameters.put("prompt", "select_account"))));
        http.oauth2Login(login -> login.clientRegistrationRepository(registrations)
                .authorizedClientRepository(new NoTokens())
                .authorizationEndpoint(start -> start.authorizationRequestResolver(requests))
                .redirectionEndpoint(back -> back.baseUri("/api/v1/auth/callback/*"))
                .userInfoEndpoint(user -> user.oidcUserService(this::findAccount))
                .successHandler(this::signedIn)
                .failureHandler(this::failed));
    }

    private ClientRegistration registration() {
        return ClientRegistration.withRegistrationId("google")
                .clientId(properties.clientId())
                .clientSecret(properties.clientSecret())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/api/v1/auth/callback/{registrationId}")
                .scope("openid", "email", "profile")
                .authorizationUri(properties.authorizationUri())
                .tokenUri(properties.tokenUri())
                .jwkSetUri(properties.keysUri())
                .issuerUri(properties.issuer())
                .userNameAttributeName("sub")
                .build();
    }

    private GoogleUser findAccount(OidcUserRequest request) {
        var token = request.getIdToken();
        if (token.getEmail() == null || !token.getEmail().contains("@")) {
            throw refused("unverified");
        }
        var google = new GoogleIdentity(
                token.getSubject(),
                token.getEmail(),
                Boolean.TRUE.equals(token.getEmailVerified()),
                token.getClaimAsString("hd"),
                token.getFullName());
        try {
            return new GoogleUser(signIn(google), token);
        } catch (Refused e) {
            throw refused(e.getMessage());
        }
    }

    private StoreUser signIn(GoogleIdentity google) {
        try {
            return accounts.signIn(google);
        } catch (DataIntegrityViolationException e) {
            return accounts.signIn(google); // Two tabs at once: the other one has just created the account.
        }
    }

    private void signedIn(HttpServletRequest request, HttpServletResponse response, Authentication google)
            throws IOException {
        var account = ((GoogleUser) google.getPrincipal()).account;
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(account, null, account.getAuthorities()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        response.sendRedirect("/login?google=done");
    }

    private void failed(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        var code = e instanceof OAuth2AuthenticationException oauth
                ? oauth.getError().getErrorCode()
                : "";
        var reason = switch (code) {
            case "exists", "unverified" -> code;
            case "access_denied" -> "cancelled";
            default -> "failed";
        };
        if ("failed".equals(reason)) {
            // Anybody can cause this with a made-up address, so keep it short and free of their text.
            log.warn("Google login failed: {}", code.replaceAll("\\W", "_"));
        }
        response.sendRedirect("/login?google=" + reason);
    }

    private static OAuth2AuthenticationException refused(String reason) {
        return new OAuth2AuthenticationException(new OAuth2Error(reason));
    }
}
