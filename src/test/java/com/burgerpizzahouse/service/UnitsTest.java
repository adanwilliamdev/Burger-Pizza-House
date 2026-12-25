package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UnitsTest {

    private static void assertConverts(String quantity, String from, String to, String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo(Units.convert(new BigDecimal(quantity), from, to)));
    }

    @Test
    void convertsMassAndVolume() {
        assertConverts("300", "g", "kg", "0.3");
        assertConverts("0.25", "kg", "g", "250");
        assertConverts("200", "ml", "L", "0.2");
        assertConverts("1.5", "L", "ml", "1500");
        assertConverts("2", "unidade", "un", "2");
    }

    @Test
    void refusesIncompatibleUnits() {
        assertFalse(Units.compatible("g", "L"));
        assertFalse(Units.compatible("un", "kg"));
        assertThrows(BusinessException.class, () -> Units.convert(BigDecimal.ONE, "ml", "kg"));
    }
}
