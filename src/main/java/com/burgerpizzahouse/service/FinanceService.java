package com.burgerpizzahouse.service;

import com.burgerpizzahouse.repository.RefundRepository;
import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.domain.ExpenseCategory;
import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.dto.FinanceDtos.CategoryTotal;
import com.burgerpizzahouse.dto.FinanceDtos.FinanceSummary;
import com.burgerpizzahouse.repository.ExpenseRepository;
import com.burgerpizzahouse.repository.OrderItemRepository;
import com.burgerpizzahouse.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resultado do mês.
 * <ul>
 *   <li><b>Resultado gerencial</b> (competência): receita e CMV dos pedidos criados no mês (cancelados não contam),
 *       menos as despesas operacionais pagas no mês. Insumos ficam de fora das despesas porque já entram no CMV.</li>
 *   <li><b>Fluxo de caixa</b>: entradas = pedidos pagos no mês, menos os estornos feitos no mês; saídas = todas as despesas pagas no mês
 *       (inclusive compras de insumos).</li>
 * </ul>
 */
@Service
public class FinanceService {

    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final ExpenseRepository expenses;
    private final AppProperties props;
    private final RefundRepository refunds;

    public FinanceService(OrderRepository orders, OrderItemRepository orderItems, ExpenseRepository expenses,
                          AppProperties props, RefundRepository refunds) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.expenses = expenses;
        this.props = props;
        this.refunds = refunds;
    }

    @Transactional(readOnly = true)
    public FinanceSummary summary(YearMonth month) {
        YearMonth target = month == null ? YearMonth.now(props.zone()) : month;
        ZoneId zone = props.zone();
        Instant from = target.atDay(1).atStartOfDay(zone).toInstant();
        Instant to = target.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant();

        BigDecimal revenue = Money.round(Money.orZero(orders.sumTotalExcludingBetween(OrderStatus.CANCELLED, from, to)));
        BigDecimal cogs = Money.round(Money.orZero(orderItems.costOfGoodsSold(OrderStatus.CANCELLED, from, to)));
        BigDecimal grossProfit = revenue.subtract(cogs);

        List<CategoryTotal> byCategory = new ArrayList<>();
        BigDecimal cashOut = BigDecimal.ZERO;
        BigDecimal operating = BigDecimal.ZERO;
        for (Object[] row : expenses.sumPaidByCategory(from, to)) {
            ExpenseCategory category = (ExpenseCategory) row[0];
            BigDecimal amount = Money.round((BigDecimal) row[1]);
            byCategory.add(new CategoryTotal(category, amount));
            cashOut = cashOut.add(amount);
            if (category.isOperating()) {
                operating = operating.add(amount);
            }
        }
        BigDecimal operatingProfit = grossProfit.subtract(operating);
        BigDecimal refunded = Money.round(Money.orZero(refunds.sumBetween(from, to)));
        BigDecimal cashIn = Money.round(Money.orZero(orders.sumPaidBetween(from, to))).subtract(refunded);

        LocalDate today = LocalDate.now(zone);
        return new FinanceSummary(target, revenue, cogs, grossProfit, Money.percent(grossProfit, revenue),
                operating, operatingProfit, Money.percent(operatingProfit, revenue),
                refunded, cashIn, cashOut, cashIn.subtract(cashOut), byCategory,
                Money.round(Money.orZero(expenses.sumOpen())), expenses.countOpen(),
                Money.round(Money.orZero(expenses.sumOverdue(today))), expenses.countOverdue(today));
    }
}
