package com.burgerpizzahouse.dto;

import com.burgerpizzahouse.domain.DiscountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** DTOs de cupons de desconto. */
public final class CouponDtos {

    private CouponDtos() {
    }

    public record CouponRequest(
            @NotBlank(message = "Informe o código do cupom.")
            @Size(max = 40, message = "O código pode ter no máximo 40 caracteres.")
            @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Use só letras, números, hífen ou sublinhado no código.")
            String code,
            @Size(max = 200, message = "A descrição pode ter no máximo 200 caracteres.") String description,
            @NotNull(message = "Informe o tipo de desconto.") DiscountType discountType,
            @NotNull(message = "Informe o valor do desconto.")
            @DecimalMin(value = "0", inclusive = false, message = "O desconto deve ser maior que zero.")
            BigDecimal discountValue,
            @DecimalMin(value = "0", message = "O pedido mínimo não pode ser negativo.") BigDecimal minOrder,
            @Min(value = 1, message = "O limite de usos deve ser ao menos 1.") Integer maxUses,
            LocalDate validUntil,
            boolean active) {
    }

    public record CouponResponse(
            Long id,
            String code,
            String description,
            DiscountType discountType,
            BigDecimal discountValue,
            BigDecimal minOrder,
            Integer maxUses,
            int usedCount,
            LocalDate validUntil,
            boolean active,
            /** Texto pronto: "10%" ou "R$ 5,00". */
            String discountLabel,
            /** Situação: ativo, inativo, expirado ou esgotado. */
            String status) {
    }

    /** Resultado de conferir um cupom contra um valor de pedido (sem consumir o uso). */
    public record CouponPreview(boolean valid, String message, BigDecimal discount) {
    }
}
