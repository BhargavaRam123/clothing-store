package com.clothingstore.auth;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

record RegisterRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(min = 12, max = 72) String password) {

    private static final int BCRYPT_MAX_BYTES = 72;

    /** BCrypt reads at most 72 bytes, and one character can take up to four. */
    @AssertTrue(message = "must be at most 72 bytes")
    boolean isPasswordWithinByteLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    /** Leaves the password out, so logging a request can never leak it. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + "]";
    }
}
