package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.DiscountType;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Cálculo do desconto de um cupom (sem dependência de banco, para ser fácil de testar). */
public final class CouponMath {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private CouponMath() {
    }

    /**
     * Desconto em reais sobre {@code base} (valor dos itens já sem o desconto manual). Nunca passa de {@code base}
     * e nunca é negativo; arredondado em 2 casas.
     */
    public static BigDecimal discount(DiscountType type, BigDecimal value, BigDecimal base) {
        if (base == null || base.signum() <= 0 || value == null || value.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal raw = type == DiscountType.PERCENT
                ? base.multiply(value).divide(HUNDRED, 2, RoundingMode.HALF_UP)
                : value;
        return Money.round(raw.min(base));
    }
}
