package com.clothingstore.catalogue;

import java.util.Comparator;
import java.util.List;

/** Sorts sizes the way people expect: XS to XXXL, then numbers from small to large, then anything else. */
final class SizeOrder {

    private static final List<String> LETTERS = List.of("XXS", "XS", "S", "M", "L", "XL", "XXL", "XXXL");

    static final Comparator<String> NATURAL =
            Comparator.comparingInt(SizeOrder::group).thenComparing(Comparator.naturalOrder());

    private SizeOrder() {}

    private static int group(String size) {
        int letter = LETTERS.indexOf(size);
        if (letter >= 0) {
            return letter;
        }
        // Up to six digits, so the number always fits.
        return size.matches("\\d{1,6}") ? 100 + Integer.parseInt(size) : Integer.MAX_VALUE;
    }
}
