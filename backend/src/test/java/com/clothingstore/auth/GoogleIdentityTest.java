package com.clothingstore.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GoogleIdentityTest {

    /** Google's own rules for when it speaks for an email address. */
    @ParameterizedTest
    @CsvSource({
        "asha@gmail.com,          true,  ,            true",
        "Asha@GMAIL.com,          true,  ,            true",
        "asha@company.example,    true,  company.example, true",
        "asha@company.example,    true,  ,            false",
        "asha@company.example,    true,  ' ',         false",
        "asha@gmail.com,          false, ,            false",
        "asha@notgmail.com,       true,  ,            false",
        "asha@gmail.com.evil.example, true, ,         false",
    })
    void knowsWhenGoogleControlsTheMailbox(String email, boolean verified, String domain, boolean expected) {
        assertThat(new GoogleIdentity("1", email, verified, domain, "Asha").ownsMailbox())
                .isEqualTo(expected);
    }

    @Test
    void alwaysHasAUsableName() {
        assertThat(named(" Asha\u0000Rao\n")).isEqualTo("Asha Rao");
        assertThat(named(null)).isEqualTo("asha");
        assertThat(named(" \t")).isEqualTo("asha");
        assertThat(named("x".repeat(300))).hasSize(100);
    }

    private static String named(String name) {
        return new GoogleIdentity("1", "asha@gmail.com", true, null, name).displayName();
    }
}
