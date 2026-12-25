package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.Coupon;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

    Optional<Coupon> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    List<Coupon> findAllByOrderByActiveDescCodeAsc();

    /**
     * Consome um uso de forma atômica (o próprio UPDATE confere o limite): dois pedidos simultâneos nunca passam
     * do máximo de usos. Devolve 0 se o cupom esgotou nesse meio tempo.
     */
    @Modifying
    @Query("update Coupon c set c.usedCount = c.usedCount + 1 "
            + "where c.id = :id and (c.maxUses is null or c.usedCount < c.maxUses)")
    int consumeUse(@Param("id") Long id);

    /** Devolve um uso (pedido cancelado). */
    @Modifying
    @Query("update Coupon c set c.usedCount = c.usedCount - 1 where c.id = :id and c.usedCount > 0")
    int releaseUse(@Param("id") Long id);
}
