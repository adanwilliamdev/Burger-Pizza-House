package com.burgerpizzahouse.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Curva ABC: itens ordenados por faturamento (do maior para o menor). A = os que juntos somam até 80% do total,
 * B = até 95%, C = o restante. O item que cruza o limite fica na classe em que começou.
 */
public final class AbcCurve {

    private static final BigDecimal A_LIMIT = BigDecimal.valueOf(80);
    private static final BigDecimal B_LIMIT = BigDecimal.valueOf(95);

    private AbcCurve() {
    }

    /** Classe (A, B ou C) de cada item, na mesma ordem de {@code revenuesDescending}. */
    public static List<String> classify(List<BigDecimal> revenuesDescending) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal revenue : revenuesDescending) {
            total = total.add(revenue);
        }
        List<String> classes = new ArrayList<>();
        BigDecimal before = BigDecimal.ZERO;
        for (BigDecimal revenue : revenuesDescending) {
            BigDecimal percentBefore = total.signum() == 0 ? BigDecimal.valueOf(100)
                    : before.multiply(BigDecimal.valueOf(100)).divide(total, 4, RoundingMode.HALF_UP);
            if (percentBefore.compareTo(A_LIMIT) < 0) {
                classes.add("A");
            } else if (percentBefore.compareTo(B_LIMIT) < 0) {
                classes.add("B");
            } else {
                classes.add("C");
            }
            before = before.add(revenue);
        }
        return classes;
    }
}
