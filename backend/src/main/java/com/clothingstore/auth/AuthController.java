package com.clothingstore.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login and logout are handled by Spring Security; see {@link SecurityConfig}. */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    record UserView(String fullName, String email, Role role) {}

    record SessionView(UserView user, boolean googleLogin) {}

    private final AccountService accounts;
    private final GoogleLogin google;

    AuthController(AccountService accounts, GoogleLogin google) {
        this.accounts = accounts;
        this.google = google;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@Valid @RequestBody RegisterRequest request) {
        accounts.registerCustomer(request);
    }

    /** Tells the site who is signed in and how people can sign in, and gives a new visitor their CSRF cookie. */
    @GetMapping("/session")
    SessionView session(@AuthenticationPrincipal StoreUser user) {
        return new SessionView(
                user == null ? null : new UserView(user.getFullName(), user.getUsername(), user.getRole()),
                google.enabled());
    }
}
