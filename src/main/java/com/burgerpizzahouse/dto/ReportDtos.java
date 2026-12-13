package com.burgerpizzahouse.dto;

import com.burgerpizzahouse.domain.Category;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.domain.PaymentMethod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** DTOs dos relatórios de vendas. Percentuais em pontos (12.5 = 12,5%). */
public final class ReportDtos {

    private ReportDtos() {
    }

    public record CategorySales(Category category, long units, BigDecimal revenue, BigDecimal sharePercent) {
    }

    public record MethodSales(PaymentMethod method, long orders, BigDecimal revenue, BigDecimal sharePercent) {
    }

    public record TypeSales(OrderType type, long orders, BigDecimal revenue, BigDecimal sharePercent) {
    }

    /** Pedidos por hora do dia (0-23) no fuso do negócio; {@code barHeight} é a altura relativa (0-100). */
    public record HourSales(int hour, long orders, BigDecimal revenue, int barHeight) {
    }

    /** Dia da semana: 1 = segunda ... 7 = domingo. */
    public record WeekdaySales(int day, String label, long orders, BigDecimal revenue, int barHeight) {
    }

    public record ProductSales(
            Long productId,
            String name,
            long units,
            BigDecimal revenue,
            BigDecimal cost,
            BigDecimal margin,
            BigDecimal marginPercent,
            BigDecimal sharePercent,
            String abcClass) {
    }

    public record SalesReport(
            LocalDate startDate,
            LocalDate endDate,
            long orders,
            BigDecimal revenue,
            BigDecimal averageTicket,
            BigDecimal discounts,
            BigDecimal deliveryFees,
            long cancelledOrders,
            List<CategorySales> byCategory,
            List<MethodSales> byPaymentMethod,
            List<TypeSales> byType,
            List<HourSales> byHour,
            List<WeekdaySales> byWeekday,
            List<ProductSales> products) {
    }
}
