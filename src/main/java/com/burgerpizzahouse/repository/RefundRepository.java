package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.Refund;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    Optional<Refund> findByOrderId(Long orderId);

    /** Estornos feitos no intervalo (fechamento de caixa). */
    List<Refund> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    @Query("select sum(r.amount) from Refund r where r.createdAt >= :from and r.createdAt < :to")
    BigDecimal sumBetween(@Param("from") Instant from, @Param("to") Instant to);
}
