package com.shiwansh.urlshortener.util;

/**
 * Encodes positive integers into fixed 7-character Base62 short codes.
 */
public final class Base62Encoder {

    private static final String CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int BASE = CHARS.length();
    private static final int CODE_LENGTH = 7;

    private Base62Encoder() {
    }

    public static String encode(long num) {
        if (num < 0) {
            throw new IllegalArgumentException("Number to encode must be non-negative");
        }

        StringBuilder encoded = new StringBuilder();
        long remaining = num;
        while (remaining > 0) {
            int index = (int) (remaining % BASE);
            encoded.insert(0, CHARS.charAt(index));
            remaining /= BASE;
        }

        while (encoded.length() < CODE_LENGTH) {
            encoded.insert(0, '0');
        }

        return encoded.toString();
    }
}

