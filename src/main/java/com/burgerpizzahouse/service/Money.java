package com.burgerpizzahouse.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Arredondamento monetário: 2 casas decimais, meio para cima. */
public final class Money {

    private Money() {
    }

    public static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /** Trata null como zero. */
    public static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** {@code part} como percentual de {@code whole}, com 1 casa (0 quando {@code whole} é zero). */
    public static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        if (whole == null || whole.signum() == 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        return part.multiply(BigDecimal.valueOf(100)).divide(whole, 1, RoundingMode.HALF_UP);
    }

    /** Texto em reais para mensagens ao usuário (R$ 1.234,56), com símbolos fixos (independe do locale do JRE). */
    public static String brl(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setDecimalSeparator(',');
        symbols.setGroupingSeparator('.');
        // DecimalFormat não é thread-safe: uma instância por chamada.
        return (amount.signum() < 0 ? "-" : "") + "R$ " + new DecimalFormat("#,##0.00", symbols).format(amount.abs());
    }
}
