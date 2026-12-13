package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.Order;
import com.burgerpizzahouse.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    @Override
    @EntityGraph(attributePaths = {"user"})
    Page<Order> findAll(Specification<Order> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    Optional<Order> findWithUserById(Long id);

    @EntityGraph(attributePaths = {"user"})
    List<Order> findTop5ByOrderByCreatedAtDesc();

    /** Relê o pedido com lock: dois "cancelar" simultâneos não podem devolver o estoque duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Query("select max(o.number) from Order o")
    Integer findMaxNumber();

    /** Pagamentos recebidos no intervalo (fechamento de caixa). */
    List<Order> findByPaidTrueAndPaidAtGreaterThanEqualAndPaidAtLessThan(Instant from, Instant to);

    /** Pedidos do intervalo ainda não pagos e não cancelados (a receber). */
    List<Order> findByPaidFalseAndStatusNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            OrderStatus status, Instant from, Instant to);

    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus status, Instant from, Instant to);

    long countByStatusIn(Collection<OrderStatus> statuses);

    @Query("select sum(o.total) from Order o where o.status = :status")
    BigDecimal sumTotalByStatus(@Param("status") OrderStatus status);

    @Query("select count(o) from Order o where o.createdAt >= :from and o.createdAt < :to")
    long countCreatedBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select sum(o.total) from Order o "
            + "where o.status = :status and o.createdAt >= :from and o.createdAt < :to")
    BigDecimal sumTotalByStatusBetween(@Param("status") OrderStatus status,
                                       @Param("from") Instant from, @Param("to") Instant to);

    /**
     * Faturamento (entregues) agrupado por dia no fuso do negócio. O fuso entra uma única vez
     * (GROUP BY por posição), evitando que SELECT e GROUP BY tenham placeholders diferentes.
     */
    @Query(value = "select cast(timezone(:tz, o.created_at) as date) as day, sum(o.total) as revenue "
            + "from orders o "
            + "where o.status = 'DELIVERED' and o.created_at >= :from and o.created_at < :to "
            + "group by 1 order by 1", nativeQuery = true)
    List<Object[]> revenueByLocalDay(@Param("tz") String timeZone,
                                     @Param("from") Instant from, @Param("to") Instant to);

    // ------------------------------------------------------------ clientes

    @Query("select o from Order o where o.customer.id = :customerId order by o.createdAt desc, o.id desc")
    Page<Order> findByCustomer(@Param("customerId") Long customerId, Pageable pageable);

    /** [quantidade de pedidos, total gasto, último pedido] do cliente, sem contar cancelados. */
    @Query("select count(o), sum(o.total), max(o.createdAt) from Order o "
            + "where o.customer.id = :customerId and o.status <> :excluded")
    List<Object[]> customerStats(@Param("customerId") Long customerId, @Param("excluded") OrderStatus excluded);

    @Query("select count(o) from Order o where o.customer.id = :customerId")
    long countByCustomer(@Param("customerId") Long customerId);

    /** Melhores clientes: [id, nome, pedidos, total gasto], por valor gasto. */
    @Query("select c.id, c.name, count(o), sum(o.total) from Order o join o.customer c "
            + "where o.status <> :excluded group by c.id, c.name order by sum(o.total) desc, c.name asc")
    List<Object[]> topCustomers(@Param("excluded") OrderStatus excluded, Pageable pageable);

    // ------------------------------------------------------------ cozinha

    @EntityGraph(attributePaths = {"items", "items.product"})
    @Query("select distinct o from Order o where o.status in :statuses order by o.createdAt asc")
    List<Order> findForKitchen(@Param("statuses") Collection<OrderStatus> statuses);

    // ---------------------------------------------------------- relatórios

    /** Receita (pedidos não cancelados) criada no intervalo; null se não houver. */
    @Query("select sum(o.total) from Order o where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to")
    BigDecimal sumTotalExcludingBetween(@Param("excluded") OrderStatus excluded,
                                        @Param("from") Instant from, @Param("to") Instant to);

    /** Entradas de caixa: pedidos pagos no intervalo (total líquido, sem o troco). */
    @Query("select sum(o.total) from Order o where o.paid = true and o.paidAt >= :from and o.paidAt < :to")
    BigDecimal sumPaidBetween(@Param("from") Instant from, @Param("to") Instant to);

    /** [pedidos, receita, descontos, taxas de entrega] dos pedidos não cancelados do intervalo. */
    @Query("select count(o), sum(o.total), sum(o.discount), sum(o.deliveryFee) from Order o "
            + "where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to")
    List<Object[]> salesTotals(@Param("excluded") OrderStatus excluded,
                               @Param("from") Instant from, @Param("to") Instant to);

    @Query("select o.paymentMethod, count(o), sum(o.total) from Order o "
            + "where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to "
            + "group by o.paymentMethod order by sum(o.total) desc")
    List<Object[]> salesByPaymentMethod(@Param("excluded") OrderStatus excluded,
                                        @Param("from") Instant from, @Param("to") Instant to);

    @Query("select o.type, count(o), sum(o.total) from Order o "
            + "where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to "
            + "group by o.type order by sum(o.total) desc")
    List<Object[]> salesByType(@Param("excluded") OrderStatus excluded,
                               @Param("from") Instant from, @Param("to") Instant to);

    /** Pedidos por hora do dia no fuso do negócio: [hora 0-23, pedidos, receita]. */
    @Query(value = "select cast(extract(hour from timezone(:tz, o.created_at)) as integer) as h, "
            + "count(*), sum(o.total) from orders o "
            + "where o.status <> 'CANCELLED' and o.created_at >= :from and o.created_at < :to "
            + "group by 1 order by 1", nativeQuery = true)
    List<Object[]> salesByHour(@Param("tz") String timeZone, @Param("from") Instant from, @Param("to") Instant to);

    /** Pedidos por dia da semana (1 = segunda ... 7 = domingo): [dia, pedidos, receita]. */
    @Query(value = "select cast(extract(isodow from timezone(:tz, o.created_at)) as integer) as d, "
            + "count(*), sum(o.total) from orders o "
            + "where o.status <> 'CANCELLED' and o.created_at >= :from and o.created_at < :to "
            + "group by 1 order by 1", nativeQuery = true)
    List<Object[]> salesByWeekday(@Param("tz") String timeZone, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(o) from Order o where o.status = :status and o.createdAt >= :from and o.createdAt < :to")
    long countByStatusBetween(@Param("status") OrderStatus status, @Param("from") Instant from, @Param("to") Instant to);

    /** Exportação: pedidos do intervalo, do mais antigo para o mais novo. */
    @Query("select o from Order o where o.createdAt >= :from and o.createdAt < :to order by o.createdAt asc, o.id asc")
    List<Order> findForExport(@Param("from") Instant from, @Param("to") Instant to, Pageable pageable);
}
