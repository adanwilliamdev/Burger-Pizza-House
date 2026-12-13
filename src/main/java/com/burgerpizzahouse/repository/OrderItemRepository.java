package com.burgerpizzahouse.repository;

import com.burgerpizzahouse.domain.OrderItem;
import com.burgerpizzahouse.domain.OrderStatus;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @Query("select count(oi) from OrderItem oi where oi.product.id = :productId")
    long countByProductId(@Param("productId") Long productId);

    /** Mais vendidos (pedidos cancelados não contam): [productId, name, price, totalSold]. */
    @Query("select p.id, p.name, p.price, sum(oi.quantity) "
            + "from OrderItem oi join oi.product p join oi.order o "
            + "where o.status <> :excluded "
            + "group by p.id, p.name, p.price "
            + "order by sum(oi.quantity) desc, p.name asc")
    List<Object[]> topProducts(@Param("excluded") OrderStatus excluded, Pageable pageable);

    /** Faturamento por categoria (sem cancelados): [categoria, unidades, receita]. */
    @Query("select p.category, sum(oi.quantity), sum(oi.totalPrice) "
            + "from OrderItem oi join oi.product p join oi.order o "
            + "where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to "
            + "group by p.category order by sum(oi.totalPrice) desc")
    List<Object[]> salesByCategory(@Param("excluded") OrderStatus excluded,
                                   @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    /** Ranking de produtos por receita: [id, nome, unidades, receita, custo (unidades x custo do produto)]. */
    @Query("select p.id, p.name, sum(oi.quantity), sum(oi.totalPrice), sum(oi.quantity * p.cost) "
            + "from OrderItem oi join oi.product p join oi.order o "
            + "where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to "
            + "group by p.id, p.name order by sum(oi.totalPrice) desc, p.name asc")
    List<Object[]> productRanking(@Param("excluded") OrderStatus excluded,
                                  @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    /** Custo das mercadorias vendidas (CMV) no intervalo: soma de unidades x custo do produto. Null se não houver. */
    @Query("select sum(oi.quantity * p.cost) from OrderItem oi join oi.product p join oi.order o "
            + "where o.status <> :excluded and o.createdAt >= :from and o.createdAt < :to")
    java.math.BigDecimal costOfGoodsSold(@Param("excluded") OrderStatus excluded,
                                         @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);
}
