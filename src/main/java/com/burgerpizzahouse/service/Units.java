package com.burgerpizzahouse.service;

import java.math.BigDecimal;
import java.util.Locale;

/** Conversão entre as unidades da receita e do ingrediente (g e kg, ml e L). */
public final class Units {

    private Units() {
    }

    private static String canonical(String unit) {
        String u = unit == null ? "" : unit.strip().toLowerCase(Locale.ROOT);
        return switch (u) {
            case "g", "gr", "grama", "gramas" -> "g";
            case "kg", "quilo", "quilos", "kilo", "kilos" -> "kg";
            case "ml" -> "ml";
            case "l", "lt", "litro", "litros" -> "l";
            case "un", "und", "unid", "unidade", "unidades" -> "un";
            default -> u;
        };
    }

    /** Quantas unidades base (g ou ml) há em uma unidade; {@code null} se a unidade não é conversível. */
    private static BigDecimal factor(String canonical) {
        return switch (canonical) {
            case "g", "ml" -> BigDecimal.ONE;
            case "kg", "l" -> BigDecimal.valueOf(1000);
            default -> null;
        };
    }

    private static boolean isMass(String canonical) {
        return canonical.equals("g") || canonical.equals("kg");
    }

    public static boolean compatible(String from, String to) {
        String a = canonical(from);
        String b = canonical(to);
        return a.equals(b) || (factor(a) != null && factor(b) != null && isMass(a) == isMass(b));
    }

    /** Converte a quantidade de {@code from} para {@code to}; unidades incompatíveis são recusadas. */
    public static BigDecimal convert(BigDecimal quantity, String from, String to) {
        if (!compatible(from, to)) {
            throw new BusinessException("A unidade \"" + from + "\" não pode ser convertida para \"" + to + "\".");
        }
        String a = canonical(from);
        String b = canonical(to);
        if (a.equals(b)) {
            return quantity;
        }
        // fatores são 1 ou 1000: a divisão é sempre exata
        return quantity.multiply(factor(a)).divide(factor(b));
    }
}
