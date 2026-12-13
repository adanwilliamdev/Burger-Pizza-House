package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.burgerpizzahouse.domain.DiscountType;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CouponMathTest {

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    @Test
    void percentIsAppliedOnTheBaseAndRoundedToCents() {
        assertEquals(d("8.99"), CouponMath.discount(DiscountType.PERCENT, d("10"), d("89.90")));
        assertEquals(d("5.00"), CouponMath.discount(DiscountType.PERCENT, d("12.5"), d("40.00")));
    }

    @Test
    void fixedDiscountNeverExceedsTheBase() {
        assertEquals(d("5.00"), CouponMath.discount(DiscountType.FIXED, d("5"), d("30")));
        assertEquals(d("30.00"), CouponMath.discount(DiscountType.FIXED, d("50"), d("30")));
        assertEquals(d("30.00"), CouponMath.discount(DiscountType.PERCENT, d("100"), d("30")));
    }

    @Test
    void emptyBaseOrValueGivesZero() {
        assertEquals(d("0.00"), CouponMath.discount(DiscountType.FIXED, d("5"), BigDecimal.ZERO));
        assertEquals(d("0.00"), CouponMath.discount(DiscountType.PERCENT, BigDecimal.ZERO, d("30")));
        assertEquals(d("0.00"), CouponMath.discount(DiscountType.FIXED, null, d("30")));
    }
}
