package com.burgerpizzahouse.service;

import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.domain.Category;
import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.domain.PaymentMethod;
import com.burgerpizzahouse.dto.ReportDtos.CategorySales;
import com.burgerpizzahouse.dto.ReportDtos.HourSales;
import com.burgerpizzahouse.dto.ReportDtos.MethodSales;
import com.burgerpizzahouse.dto.ReportDtos.ProductSales;
import com.burgerpizzahouse.dto.ReportDtos.SalesReport;
import com.burgerpizzahouse.dto.ReportDtos.TypeSales;
import com.burgerpizzahouse.dto.ReportDtos.WeekdaySales;
import com.burgerpizzahouse.repository.OrderItemRepository;
import com.burgerpizzahouse.repository.OrderRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Relatórios de vendas de um período (pedidos cancelados não entram nos valores, só na contagem de cancelados). */
@Service
public class ReportService {

    /** Limite do período, para uma consulta não varrer anos de pedidos de uma vez. */
    public static final int MAX_DAYS = 366;
    private static final int MAX_EXPORT_ROWS = 20_000;
    private static final String[] WEEKDAYS = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};

    /** Uma linha da exportação de pedidos. */
    public record OrderExportRow(int number, Instant createdAt, String customerName, String customerPhone,
                                 OrderType type, OrderStatus status, PaymentMethod paymentMethod, boolean paid,
                                 BigDecimal subtotal, BigDecimal discount, BigDecimal deliveryFee, BigDecimal total,
                                 String couponCode) {
    }

    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final AppProperties props;

    public ReportService(OrderRepository orders, OrderItemRepository orderItems, AppProperties props) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.props = props;
    }

    /** Padrão: do primeiro dia do mês até hoje. */
    public LocalDate[] normalizePeriod(LocalDate start, LocalDate end) {
        LocalDate today = LocalDate.now(props.zone());
        LocalDate from = start == null ? today.withDayOfMonth(1) : start;
        LocalDate to = end == null ? today : end;
        if (from.isAfter(to)) {
            LocalDate swap = from;
            from = to;
            to = swap;
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw new BusinessException("O período do relatório pode ter no máximo " + MAX_DAYS + " dias.");
        }
        return new LocalDate[] {from, to};
    }

    @Transactional(readOnly = true)
    public SalesReport sales(LocalDate start, LocalDate end) {
        LocalDate[] period = normalizePeriod(start, end);
        Instant from = period[0].atStartOfDay(props.zone()).toInstant();
        Instant to = period[1].plusDays(1).atStartOfDay(props.zone()).toInstant();
        String tz = props.zone().getId();

        long orderCount = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal discounts = BigDecimal.ZERO;
        BigDecimal fees = BigDecimal.ZERO;
        List<Object[]> totals = orders.salesTotals(OrderStatus.CANCELLED, from, to);
        if (!totals.isEmpty()) {
            Object[] row = totals.get(0);
            orderCount = row[0] == null ? 0 : ((Number) row[0]).longValue();
            revenue = Money.round(Money.orZero((BigDecimal) row[1]));
            discounts = Money.round(Money.orZero((BigDecimal) row[2]));
            fees = Money.round(Money.orZero((BigDecimal) row[3]));
        }
        BigDecimal ticket = orderCount == 0 ? BigDecimal.ZERO.setScale(2)
                : revenue.divide(BigDecimal.valueOf(orderCount), 2, RoundingMode.HALF_UP);
        long cancelled = orders.countByStatusBetween(OrderStatus.CANCELLED, from, to);

        return new SalesReport(period[0], period[1], orderCount, revenue, ticket, discounts, fees, cancelled,
                byCategory(from, to, revenue), byMethod(from, to, revenue), byType(from, to, revenue),
                byHour(tz, from, to), byWeekday(tz, from, to), products(from, to));
    }

    @Transactional(readOnly = true)
    public List<OrderExportRow> exportOrders(LocalDate start, LocalDate end) {
        LocalDate[] period = normalizePeriod(start, end);
        Instant from = period[0].atStartOfDay(props.zone()).toInstant();
        Instant to = period[1].plusDays(1).atStartOfDay(props.zone()).toInstant();
        return orders.findForExport(from, to, PageRequest.of(0, MAX_EXPORT_ROWS)).stream()
                .map(o -> new OrderExportRow(o.getNumber(), o.getCreatedAt(), o.getCustomerName(),
                        o.getCustomerPhone(), o.getType(), o.getStatus(), o.getPaymentMethod(), o.isPaid(),
                        o.subtotal(), o.getDiscount(), o.getDeliveryFee(), o.getTotal(), o.getCouponCode()))
                .toList();
    }

    // ---------------------------------------------------------------- blocos

    private List<CategorySales> byCategory(Instant from, Instant to, BigDecimal totalRevenue) {
        List<CategorySales> out = new ArrayList<>();
        for (Object[] row : orderItems.salesByCategory(OrderStatus.CANCELLED, from, to)) {
            BigDecimal value = Money.round((BigDecimal) row[2]);
            out.add(new CategorySales((Category) row[0], ((Number) row[1]).longValue(), value,
                    Money.percent(value, itemsTotal(totalRevenue, value))));
        }
        return out;
    }

    /** Participação sobre o total vendido; evita dividir por zero e percentuais acima de 100%. */
    private static BigDecimal itemsTotal(BigDecimal totalRevenue, BigDecimal part) {
        return totalRevenue.max(part);
    }

    private List<MethodSales> byMethod(Instant from, Instant to, BigDecimal totalRevenue) {
        List<MethodSales> out = new ArrayList<>();
        for (Object[] row : orders.salesByPaymentMethod(OrderStatus.CANCELLED, from, to)) {
            BigDecimal value = Money.round((BigDecimal) row[2]);
            out.add(new MethodSales((PaymentMethod) row[0], ((Number) row[1]).longValue(), value,
                    Money.percent(value, itemsTotal(totalRevenue, value))));
        }
        return out;
    }

    private List<TypeSales> byType(Instant from, Instant to, BigDecimal totalRevenue) {
        List<TypeSales> out = new ArrayList<>();
        for (Object[] row : orders.salesByType(OrderStatus.CANCELLED, from, to)) {
            BigDecimal value = Money.round((BigDecimal) row[2]);
            out.add(new TypeSales((OrderType) row[0], ((Number) row[1]).longValue(), value,
                    Money.percent(value, itemsTotal(totalRevenue, value))));
        }
        return out;
    }

    private List<HourSales> byHour(String tz, Instant from, Instant to) {
        long[] count = new long[24];
        BigDecimal[] revenue = new BigDecimal[24];
        java.util.Arrays.fill(revenue, BigDecimal.ZERO);
        for (Object[] row : orders.salesByHour(tz, from, to)) {
            int hour = ((Number) row[0]).intValue();
            if (hour >= 0 && hour < 24) {
                count[hour] = ((Number) row[1]).longValue();
                revenue[hour] = Money.round((BigDecimal) row[2]);
            }
        }
        BigDecimal max = BigDecimal.ZERO;
        for (BigDecimal r : revenue) {
            max = max.max(r);
        }
        List<HourSales> out = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            out.add(new HourSales(h, count[h], revenue[h], height(revenue[h], max)));
        }
        return out;
    }

    private List<WeekdaySales> byWeekday(String tz, Instant from, Instant to) {
        long[] count = new long[7];
        BigDecimal[] revenue = new BigDecimal[7];
        java.util.Arrays.fill(revenue, BigDecimal.ZERO);
        for (Object[] row : orders.salesByWeekday(tz, from, to)) {
            int day = ((Number) row[0]).intValue();
            if (day >= 1 && day <= 7) {
                count[day - 1] = ((Number) row[1]).longValue();
                revenue[day - 1] = Money.round((BigDecimal) row[2]);
            }
        }
        BigDecimal max = BigDecimal.ZERO;
        for (BigDecimal r : revenue) {
            max = max.max(r);
        }
        List<WeekdaySales> out = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            out.add(new WeekdaySales(d + 1, WEEKDAYS[d], count[d], revenue[d], height(revenue[d], max)));
        }
        return out;
    }

    private List<ProductSales> products(Instant from, Instant to) {
        List<Object[]> rows = orderItems.productRanking(OrderStatus.CANCELLED, from, to);
        BigDecimal total = BigDecimal.ZERO;
        List<BigDecimal> revenues = new ArrayList<>();
        for (Object[] row : rows) {
            BigDecimal revenue = Money.round((BigDecimal) row[3]);
            revenues.add(revenue);
            total = total.add(revenue);
        }
        List<String> classes = AbcCurve.classify(revenues);
        List<ProductSales> out = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Object[] row = rows.get(i);
            BigDecimal revenue = revenues.get(i);
            BigDecimal cost = Money.round(Money.orZero((BigDecimal) row[4]));
            BigDecimal margin = revenue.subtract(cost);
            out.add(new ProductSales(((Number) row[0]).longValue(), (String) row[1], ((Number) row[2]).longValue(),
                    revenue, cost, margin, Money.percent(margin, revenue), Money.percent(revenue, total),
                    classes.get(i)));
        }
        return out;
    }

    private static int height(BigDecimal value, BigDecimal max) {
        if (max.signum() == 0) {
            return 0;
        }
        return value.multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
    }
}
