package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.Purchase;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    @EntityGraph(attributePaths = {"supplier", "user"})
    @Query("select p from Purchase p order by p.purchasedOn desc, p.id desc")
    Page<Purchase> findPage(Pageable pageable);

    @EntityGraph(attributePaths = {"supplier", "user", "items", "items.ingredient"})
    Optional<Purchase> findWithDetailsById(Long id);

    @Query("select count(p) from Purchase p where p.supplier.id = :supplierId")
    long countForSupplier(@Param("supplierId") Long supplierId);
}
