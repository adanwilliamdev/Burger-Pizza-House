package com.burgerpizzahouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/** DTOs de clientes. Os nomes JSON saem em snake_case. */
public final class CustomerDtos {

    private CustomerDtos() {
    }

    public record CustomerRequest(
            @NotBlank(message = "Informe o nome do cliente.")
            @Size(max = 150, message = "O nome pode ter no máximo 150 caracteres.") String name,
            @Size(max = 30, message = "O telefone pode ter no máximo 30 caracteres.") String phone,
            @Size(max = 255, message = "O endereço pode ter no máximo 255 caracteres.") String address,
            String notes) {
    }

    public record CustomerResponse(
            Long id,
            String name,
            String phone,
            String address,
            String notes,
            boolean active,
            Instant createdAt) {
    }

    /** Cliente com o resumo de compras (pedidos cancelados não contam). */
    public record CustomerDetailResponse(
            CustomerResponse customer,
            long orderCount,
            BigDecimal totalSpent,
            BigDecimal averageTicket,
            Instant lastOrderAt) {
    }

    public record TopCustomer(Long id, String name, long orders, BigDecimal totalSpent) {
    }
}
