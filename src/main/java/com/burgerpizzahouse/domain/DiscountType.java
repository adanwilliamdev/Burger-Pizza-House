package com.burgerpizzahouse.domain;

/** Como o valor de um cupom é interpretado. */
public enum DiscountType {
    PERCENT("Percentual (%)"),
    FIXED("Valor fixo (R$)");

    private final String label;

    DiscountType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
