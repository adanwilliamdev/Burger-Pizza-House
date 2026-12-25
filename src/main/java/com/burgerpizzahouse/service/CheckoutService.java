package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Coupon;
import com.burgerpizzahouse.domain.Order;
import com.burgerpizzahouse.dto.OrderDtos.OrderCreateRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderResponse;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.OrderRepository;
import java.math.BigDecimal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finalização de pedido: cria o pedido (estoque, número, auditoria — {@link OrderService#create}) e, na MESMA
 * transação, aplica o cupom e liga o pedido ao cadastro do cliente. Qualquer falha (cupom inválido ou esgotado,
 * pedido mínimo, estoque) desfaz tudo.
 */
@Service
public class CheckoutService {

    private final OrderService orders;
    private final OrderRepository orderRepository;
    private final CustomerService customers;
    private final CouponService coupons;
    private final AuditLogRepository audits;
    private final ApplicationEventPublisher events;

    public CheckoutService(OrderService orders, OrderRepository orderRepository, CustomerService customers,
                           CouponService coupons, AuditLogRepository audits, ApplicationEventPublisher events) {
        this.orders = orders;
        this.orderRepository = orderRepository;
        this.customers = customers;
        this.coupons = coupons;
        this.audits = audits;
        this.events = events;
    }

    @Transactional
    public OrderResponse create(Long userId, OrderCreateRequest request) {
        return create(userId, request, null);
    }

    @Transactional
    public OrderResponse create(Long userId, OrderCreateRequest request, String clientIp) {
        // Confere o cupom antes de mexer no estoque: código errado falha rápido.
        Coupon coupon = coupons.requireUsable(request.couponCode());

        OrderResponse created = orders.create(userId, request, clientIp);
        Order order = orderRepository.findById(created.id())
                .orElseThrow(() -> new BusinessException("Pedido não encontrado após a criação."));

        if (coupon != null) {
            BigDecimal itemsSubtotal = order.subtotal();
            coupons.assertMinOrder(coupon, itemsSubtotal);
            BigDecimal base = itemsSubtotal.subtract(order.getDiscount());
            BigDecimal couponDiscount = CouponMath.discount(coupon.getDiscountType(), coupon.getDiscountValue(), base);
            if (couponDiscount.signum() > 0) {
                if (!coupons.consume(coupon.getId())) {
                    throw BusinessException.conflict("O cupom " + coupon.getCode() + " acabou de atingir o limite de usos.");
                }
                order.setDiscount(order.getDiscount().add(couponDiscount));
                order.setTotal(order.getTotal().subtract(couponDiscount));
                order.setCouponCode(coupon.getCode());
                order.setCouponId(coupon.getId());
                audits.save(new AuditLog(userId, "APPLY_COUPON", "Order", String.valueOf(order.getId()),
                        "Cupom " + coupon.getCode() + " aplicado no pedido #" + order.getNumber() + ": -"
                                + couponDiscount.toPlainString()));
            }
        }

        order.setCustomer(customers.findOrCreateForOrder(order.getCustomerName(), order.getCustomerPhone(),
                order.getCustomerAddress()));
        orderRepository.saveAndFlush(order);
        events.publishEvent(new DashboardChangedEvent());
        return Mappers.toResponse(order);
    }
}
