package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.Expense;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpenseRepository extends JpaRepository<Expense, Long>, JpaSpecificationExecutor<Expense> {

    /** Despesas pagas no intervalo (regime de caixa). Pode devolver null quando não há nenhuma. */
    @Query("select sum(e.amount) from Expense e where e.paid = true and e.paidAt >= :from and e.paidAt < :to")
    BigDecimal sumPaidBetween(@Param("from") Instant from, @Param("to") Instant to);

    /** [category, total] das despesas pagas no intervalo, da maior para a menor. */
    @Query("select e.category, sum(e.amount) from Expense e "
            + "where e.paid = true and e.paidAt >= :from and e.paidAt < :to "
            + "group by e.category order by sum(e.amount) desc")
    List<Object[]> sumPaidByCategory(@Param("from") Instant from, @Param("to") Instant to);

    /** Total ainda a pagar (null se nada em aberto). */
    @Query("select sum(e.amount) from Expense e where e.paid = false")
    BigDecimal sumOpen();

    @Query("select count(e) from Expense e where e.paid = false")
    long countOpen();

    @Query("select sum(e.amount) from Expense e where e.paid = false and e.dueDate < :today")
    BigDecimal sumOverdue(@Param("today") LocalDate today);

    @Query("select count(e) from Expense e where e.paid = false and e.dueDate < :today")
    long countOverdue(@Param("today") LocalDate today);
}
