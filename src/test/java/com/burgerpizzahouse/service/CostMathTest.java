package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CostMathTest {

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    @Test
    void averagesCurrentStockWithThePurchase() {
        // 10 un a R$ 2,00 + 10 un a R$ 4,00 = R$ 3,00 de custo médio
        assertEquals(d("3.0000"), CostMath.weightedAverage(d("10"), d("2"), d("10"), d("4")));
        // 30 un a R$ 1,00 + 10 un a R$ 5,00 = R$ 2,00
        assertEquals(d("2.0000"), CostMath.weightedAverage(d("30"), d("1"), d("10"), d("5")));
    }

    @Test
    void withoutPreviousStockTheNewCostWins() {
        assertEquals(d("4.0000"), CostMath.weightedAverage(BigDecimal.ZERO, d("9"), d("10"), d("4")));
        assertEquals(d("4.0000"), CostMath.weightedAverage(null, null, d("10"), d("4")));
    }
}
