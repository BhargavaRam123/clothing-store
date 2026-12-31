package com.clothingstore.catalogue;

import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;

/** Readable web addresses such as {@code linen-shirt-3f9a1c2b}. */
final class Slugs {

    private Slugs() {}

    static String unique(String name) {
        var words = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        // Names written only in another script leave nothing behind.
        var readable = words.isEmpty() ? "product" : words;
        return readable + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
