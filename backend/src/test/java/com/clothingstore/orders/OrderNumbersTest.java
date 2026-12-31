package com.clothingstore.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class OrderNumbersTest {

    @Test
    void numbersAreReadableAndDoNotRepeat() {
        var numbers = Stream.generate(OrderNumbers::next).limit(1000).toList();
        assertThat(numbers).allMatch(number -> number.matches("CS-[2-9A-HJKMNP-Z]{8}"));
        assertThat(numbers).doesNotHaveDuplicates();
    }
}
