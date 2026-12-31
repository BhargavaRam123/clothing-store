package com.clothingstore.payments;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SignaturesTest {

    private static final byte[] MESSAGE =
            "The quick brown fox jumps over the lazy dog".getBytes(StandardCharsets.UTF_8);
    /** A published example, so this does not merely compare our code with itself. */
    private static final String KNOWN = "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8";

    @Test
    void agreesWithAPublishedExample() {
        assertThat(Signatures.sign("key", MESSAGE)).isEqualTo(KNOWN);
        assertThat(Signatures.matches("key", MESSAGE, KNOWN)).isTrue();
    }

    @Test
    void refusesEverythingElse() {
        assertThat(Signatures.matches("other key", MESSAGE, KNOWN)).isFalse();
        assertThat(Signatures.matches("key", "another message".getBytes(StandardCharsets.UTF_8), KNOWN))
                .isFalse();
        assertThat(Signatures.matches("key", MESSAGE, KNOWN.substring(1))).isFalse();
        assertThat(Signatures.matches("key", MESSAGE, "")).isFalse();
        assertThat(Signatures.matches("key", MESSAGE, null)).isFalse();
    }
}
