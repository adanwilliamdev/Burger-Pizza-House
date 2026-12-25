package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.Ingredient;
import com.burgerpizzahouse.domain.Product;
import com.burgerpizzahouse.domain.ProductIngredient;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/** Custo de um produto a partir da receita e do custo atual dos ingredientes. */
public final class RecipeCost {

    private RecipeCost() {
    }

    /** Custo por unidade vendida; vazio se não há receita ou se alguma linha tem unidade incompatível. */
    public static Optional<BigDecimal> of(Product product) {
        if (product.getIngredients().isEmpty()) {
            return Optional.empty();
        }
        BigDecimal total = BigDecimal.ZERO;
        for (ProductIngredient line : product.getIngredients()) {
            Ingredient ingredient = line.getIngredient();
            if (!Units.compatible(line.getUnit(), ingredient.getUnit())) {
                return Optional.empty();
            }
            total = total.add(Units.convert(line.getQuantity(), line.getUnit(), ingredient.getUnit())
                    .multiply(ingredient.getCostPerUnit()));
        }
        return Optional.of(total.setScale(4, RoundingMode.HALF_UP));
    }
}
