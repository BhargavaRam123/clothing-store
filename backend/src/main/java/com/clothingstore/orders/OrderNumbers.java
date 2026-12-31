package com.clothingstore.orders;

import java.security.SecureRandom;

/**
 * Short numbers people can read out, such as {@code CS-7K3M9QXB}. They are random, because counting up
 * would tell competitors how much we sell.
 */
final class OrderNumbers {

    /** Without 0, O, 1, I and L, which are easy to mix up. */
    private static final String LETTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

    private static final SecureRandom RANDOM = new SecureRandom();

    private OrderNumbers() {}

    static String next() {
        var number = new StringBuilder("CS-");
        for (int i = 0; i < 8; i++) {
            number.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
        }
        return number.toString();
    }
}
