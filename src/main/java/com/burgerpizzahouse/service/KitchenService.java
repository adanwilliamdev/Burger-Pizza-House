package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.Order;
import com.burgerpizzahouse.domain.OrderItem;
import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.dto.KitchenDtos.KitchenBoard;
import com.burgerpizzahouse.dto.KitchenDtos.KitchenItem;
import com.burgerpizzahouse.dto.KitchenDtos.KitchenTicket;
import com.burgerpizzahouse.repository.OrderRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Painel da cozinha: pedidos em andamento agrupados por etapa, com tempo de espera e atraso. */
@Service
public class KitchenService {

    private static final List<OrderStatus> VISIBLE = List.of(OrderStatus.PENDING, OrderStatus.CONFIRMED,
            OrderStatus.PREPARING, OrderStatus.READY);

    private final OrderRepository orders;

    public KitchenService(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public KitchenBoard board() {
        Instant now = Instant.now();
        List<KitchenTicket> incoming = new ArrayList<>();
        List<KitchenTicket> preparing = new ArrayList<>();
        List<KitchenTicket> ready = new ArrayList<>();
        for (Order order : orders.findForKitchen(VISIBLE)) {
            KitchenTicket ticket = toTicket(order, now);
            switch (order.getStatus()) {
                case PENDING, CONFIRMED -> incoming.add(ticket);
                case PREPARING -> preparing.add(ticket);
                default -> ready.add(ticket);
            }
        }
        return new KitchenBoard(incoming, preparing, ready);
    }

    /** Próxima etapa do fluxo normal (o cancelamento fica na tela do pedido, que exige motivo). */
    static OrderStatus nextStep(OrderStatus status, OrderType type) {
        return switch (status) {
            case PENDING -> OrderStatus.CONFIRMED;
            case CONFIRMED -> OrderStatus.PREPARING;
            case PREPARING -> OrderStatus.READY;
            case READY -> type == OrderType.DELIVERY ? OrderStatus.DELIVERING : OrderStatus.DELIVERED;
            default -> null;
        };
    }

    private static KitchenTicket toTicket(Order order, Instant now) {
        long minutes = Math.max(0, Duration.between(order.getCreatedAt(), now).toMinutes());
        int expected = 0;
        List<KitchenItem> items = new ArrayList<>();
        for (OrderItem item : order.getItems()) {
            expected = Math.max(expected, item.getProduct().getPreparationTime());
            items.add(new KitchenItem(item.getProduct().getName(), item.getQuantity(), item.getNotes(),
                    List.copyOf(item.getHalfFlavors())));
        }
        boolean late = order.getStatus() != OrderStatus.READY && minutes > expected;
        return new KitchenTicket(order.getId(), order.getNumber(), order.getType(), order.getStatus(), minutes, late,
                order.getCustomerName(), order.getNote(), items, nextStep(order.getStatus(), order.getType()));
    }
}
