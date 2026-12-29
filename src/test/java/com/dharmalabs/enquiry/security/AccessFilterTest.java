package com.dharmalabs.enquiry.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The app must not start without a usable key. */
class AccessFilterTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "                                ", "shortshortshortshortshortshort1",
            "has a space in it and is long enough"})
    void refusesToStartWithoutAUsableKey(String key) {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new AccessFilter(key, 10, 60, false, new ObjectMapper()));
        if (!key.isBlank()) {
            assertFalse(e.getMessage().contains(key));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {32, 64})
    void startsWithALongEnoughKey(int length) {
        assertDoesNotThrow(() -> new AccessFilter("k".repeat(length), 10, 60, false, new ObjectMapper()));
    }
}
