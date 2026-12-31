package com.clothingstore.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class SizeOrderTest {

    @Test
    void sortsLettersThenNumbersThenTheRest() {
        assertThat(Stream.of("XL", "FREE", "L", "32", "8", "S", "9999999999", "XXL", "30", "XS", "M")
                        .sorted(SizeOrder.NATURAL))
                .containsExactly("XS", "S", "M", "L", "XL", "XXL", "8", "30", "32", "9999999999", "FREE");
    }
}
