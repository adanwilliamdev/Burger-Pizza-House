package com.burgerpizzahouse.domain;

/**
 * Categoria de despesa. {@link #INGREDIENTS} é o custo das mercadorias (vem das compras): no resultado gerencial
 * esse custo já entra pelo CMV, então fica de fora das despesas operacionais para não ser contado duas vezes.
 */
public enum ExpenseCategory {
    INGREDIENTS("Insumos (compras)", false),
    RENT("Aluguel", true),
    PAYROLL("Folha e encargos", true),
    UTILITIES("Água, luz e internet", true),
    MARKETING("Marketing", true),
    TAXES("Impostos e taxas", true),
    MAINTENANCE("Manutenção", true),
    DELIVERY("Entregadores e frete", true),
    OTHER("Outras", true);

    private final String label;
    private final boolean operating;

    ExpenseCategory(String label, boolean operating) {
        this.label = label;
        this.operating = operating;
    }

    public String getLabel() {
        return label;
    }

    /** true = despesa operacional (entra no resultado gerencial); false = custo de mercadoria (já está no CMV). */
    public boolean isOperating() {
        return operating;
    }
}
