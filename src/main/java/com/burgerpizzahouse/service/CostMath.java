package com.burgerpizzahouse.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Custo médio ponderado de um ingrediente ao receber uma compra. */
public final class CostMath {

    private CostMath() {
    }

    /**
     * Novo custo por unidade = (saldo × custo atual + qtd comprada × custo da compra) / (saldo + qtd comprada).
     * Sem saldo anterior, vale o custo da compra. Resultado com 4 casas (mesma escala da coluna).
     */
    public static BigDecimal weightedAverage(BigDecimal currentStock, BigDecimal currentCost,
                                             BigDecimal boughtQuantity, BigDecimal boughtUnitCost) {
        BigDecimal stock = currentStock == null ? BigDecimal.ZERO : currentStock.max(BigDecimal.ZERO);
        BigDecimal cost = currentCost == null ? BigDecimal.ZERO : currentCost;
        BigDecimal totalQuantity = stock.add(boughtQuantity);
        if (stock.signum() == 0 || totalQuantity.signum() <= 0) {
            return boughtUnitCost.setScale(4, RoundingMode.HALF_UP);
        }
        BigDecimal totalValue = stock.multiply(cost).add(boughtQuantity.multiply(boughtUnitCost));
        return totalValue.divide(totalQuantity, 4, RoundingMode.HALF_UP);
    }
}
