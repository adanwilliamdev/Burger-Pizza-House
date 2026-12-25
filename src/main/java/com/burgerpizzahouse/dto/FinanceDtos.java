package com.burgerpizzahouse.dto;

import com.burgerpizzahouse.domain.ExpenseCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** DTOs do financeiro: despesas (contas a pagar) e resultado do mês. */
public final class FinanceDtos {

    private FinanceDtos() {
    }

    /**
     * {@code installments} (opcional, 1 a 36) repete a despesa mês a mês a partir do vencimento informado
     * (aluguel, internet...). Só vale na criação; {@code paid} marca como paga já na criação (apenas a 1ª parcela).
     */
    public record ExpenseRequest(
            @NotBlank(message = "Informe a descrição da despesa.")
            @Size(max = 200, message = "A descrição pode ter no máximo 200 caracteres.") String description,
            @NotNull(message = "Informe a categoria.") ExpenseCategory category,
            @NotNull(message = "Informe o valor.")
            @DecimalMin(value = "0", inclusive = false, message = "O valor deve ser maior que zero.") BigDecimal amount,
            @NotNull(message = "Informe o vencimento.") LocalDate dueDate,
            Long supplierId,
            String note,
            boolean paid,
            @Min(value = 1, message = "O número de parcelas deve ser de 1 a 36.")
            @Max(value = 36, message = "O número de parcelas deve ser de 1 a 36.") Integer installments) {
    }

    public record ExpenseResponse(
            Long id,
            String description,
            ExpenseCategory category,
            BigDecimal amount,
            LocalDate dueDate,
            boolean paid,
            Instant paidAt,
            boolean overdue,
            Long supplierId,
            Long purchaseId,
            String note) {
    }

    public record CategoryTotal(ExpenseCategory category, BigDecimal amount) {
    }

    /**
     * Resultado gerencial do mês (competência: receita e CMV dos pedidos criados no mês, despesas operacionais
     * pagas no mês) e fluxo de caixa (entradas = pedidos pagos no mês; saídas = tudo que foi pago no mês).
     */
    public record FinanceSummary(
            YearMonth month,
            BigDecimal revenue,
            BigDecimal costOfGoodsSold,
            BigDecimal grossProfit,
            BigDecimal grossMarginPercent,
            BigDecimal operatingExpenses,
            BigDecimal operatingProfit,
            BigDecimal operatingMarginPercent,
            BigDecimal refunds,
            BigDecimal cashIn,
            BigDecimal cashOut,
            BigDecimal cashBalance,
            List<CategoryTotal> expensesByCategory,
            BigDecimal openTotal,
            long openCount,
            BigDecimal overdueTotal,
            long overdueCount) {
    }
}
