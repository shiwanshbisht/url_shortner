package com.shiwansh.urlshortener.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class Base62EncoderTest {

    @Test
    void encodesAndPadsToSevenCharacters() {
        assertEquals("0000000", Base62Encoder.encode(0));
        assertEquals("0004c93", Base62Encoder.encode(1_000_001));
        assertEquals("000000Z", Base62Encoder.encode(61));
        assertEquals("0000010", Base62Encoder.encode(62));
    }

    @Test
    void rejectsNegativeNumbers() {
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.encode(-1));
    }
}

