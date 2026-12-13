package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class AbcCurveTest {

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    @Test
    void classifiesByCumulativeShareOfRevenue() {
        // acumulado antes de cada item: 0%, 70%, 90%, 96%
        List<String> classes = AbcCurve.classify(List.of(d("700"), d("200"), d("60"), d("40")));
        assertEquals(List.of("A", "A", "B", "C"), classes);
    }

    @Test
    void singleItemIsClassA() {
        assertEquals(List.of("A"), AbcCurve.classify(List.of(d("100"))));
    }

    @Test
    void emptyListGivesEmptyResult() {
        assertEquals(List.of(), AbcCurve.classify(List.of()));
    }
}
