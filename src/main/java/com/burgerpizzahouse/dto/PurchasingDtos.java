package com.burgerpizzahouse.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** DTOs de fornecedores e compras. */
public final class PurchasingDtos {

    private PurchasingDtos() {
    }

    public record SupplierRequest(
            @NotBlank(message = "Informe o nome do fornecedor.")
            @Size(max = 150, message = "O nome pode ter no máximo 150 caracteres.") String name,
            @Size(max = 30, message = "O telefone pode ter no máximo 30 caracteres.") String phone,
            @Size(max = 255, message = "O e-mail pode ter no máximo 255 caracteres.") String email,
            String notes) {
    }

    public record SupplierResponse(Long id, String name, String phone, String email, String notes, boolean active) {
    }

    public record PurchaseItemRequest(
            @NotNull(message = "Informe o ingrediente.") Long ingredientId,
            @NotNull(message = "Informe a quantidade.")
            @DecimalMin(value = "0", inclusive = false, message = "A quantidade deve ser maior que zero.")
            BigDecimal quantity,
            @NotNull(message = "Informe o custo por unidade.")
            @DecimalMin(value = "0", message = "O custo por unidade não pode ser negativo.")
            BigDecimal unitCost) {
    }

    /**
     * Compra de mercadoria. Com {@code createExpense} a compra também gera a conta a pagar (vencimento em
     * {@code dueDate}, ou na data da compra se omitido); {@code paid} já a registra como paga.
     */
    public record PurchaseRequest(
            Long supplierId,
            LocalDate purchasedOn,
            @Size(max = 60, message = "O número da nota pode ter no máximo 60 caracteres.") String invoiceNumber,
            String note,
            @NotEmpty(message = "Informe ao menos um item da compra.") @Valid List<PurchaseItemRequest> items,
            boolean createExpense,
            LocalDate dueDate,
            boolean paid) {
    }

    public record PurchaseItemResponse(
            Long ingredientId,
            String ingredientName,
            String unit,
            BigDecimal quantity,
            BigDecimal unitCost,
            BigDecimal totalCost) {
    }

    public record PurchaseSummaryResponse(
            Long id,
            LocalDate purchasedOn,
            String supplierName,
            String invoiceNumber,
            BigDecimal total) {
    }

    public record PurchaseResponse(
            Long id,
            Long supplierId,
            String supplierName,
            String invoiceNumber,
            LocalDate purchasedOn,
            BigDecimal total,
            String note,
            String userName,
            Instant createdAt,
            List<PurchaseItemResponse> items) {
    }
}
