package com.burgerpizzahouse.dto;

import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.OrderType;
import java.util.List;

/** Painel da cozinha: comandas agrupadas por etapa. */
public final class KitchenDtos {

    private KitchenDtos() {
    }

    public record KitchenItem(String name, int quantity, String notes, List<String> halfFlavors) {
    }

    /** {@code next} é a próxima etapa do fluxo (null quando a cozinha não tem mais o que fazer). */
    public record KitchenTicket(
            Long id,
            int number,
            OrderType type,
            OrderStatus status,
            long waitingMinutes,
            boolean late,
            String customerName,
            String note,
            List<KitchenItem> items,
            OrderStatus next) {
    }

    public record KitchenBoard(List<KitchenTicket> incoming, List<KitchenTicket> preparing,
                               List<KitchenTicket> ready) {

        public boolean isEmpty() {
            return incoming.isEmpty() && preparing.isEmpty() && ready.isEmpty();
        }
    }
}
