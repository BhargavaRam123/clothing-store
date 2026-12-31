package com.clothingstore.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SlugsTest {

    @ParameterizedTest
    @CsvSource({
        "Linen Shirt, linen-shirt",
        "'  Café -- Crème! ', cafe-creme",
        "100% Cotton, 100-cotton",
        "कुर्ता, product",
    })
    void makesReadableAddresses(String name, String expected) {
        assertThat(Slugs.unique(name)).matches(expected + "-[0-9a-f]{8}");
    }

    @Test
    void productsWithTheSameNameGetDifferentAddresses() {
        assertThat(Slugs.unique("Shirt")).isNotEqualTo(Slugs.unique("Shirt"));
    }
}
