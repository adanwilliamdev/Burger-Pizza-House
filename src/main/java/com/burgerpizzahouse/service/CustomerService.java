package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Customer;
import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.dto.CustomerDtos.CustomerDetailResponse;
import com.burgerpizzahouse.dto.CustomerDtos.CustomerRequest;
import com.burgerpizzahouse.dto.CustomerDtos.CustomerResponse;
import com.burgerpizzahouse.dto.CustomerDtos.TopCustomer;
import com.burgerpizzahouse.dto.OrderDtos.OrderSummaryResponse;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.CustomerRepository;
import com.burgerpizzahouse.repository.OrderRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de clientes. O cliente é reconhecido pelo telefone (só dígitos): todo pedido com telefone válido cria
 * ou reaproveita o cadastro automaticamente, então a base de clientes se monta sozinha pelo uso do sistema.
 */
@Service
public class CustomerService {

    private static final int NAME_MAX = 150;
    private static final int ADDRESS_MAX = 255;
    private static final int PHONE_MAX = 30;

    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final AuditLogRepository audits;

    public CustomerService(CustomerRepository customers, OrderRepository orders, AuditLogRepository audits) {
        this.customers = customers;
        this.orders = orders;
        this.audits = audits;
    }

    // ------------------------------------------------------------------ consulta

    @Transactional(readOnly = true)
    public Page<CustomerResponse> list(String query, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), size, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));
        String text = query == null ? "" : query.strip();
        Page<Customer> found;
        if (text.isEmpty()) {
            found = customers.findAll(pageable);
        } else {
            String digits = text.replaceAll("\\D", "");
            found = customers.search(likePattern(text), digits.isEmpty() ? "#" : "%" + digits + "%", pageable);
        }
        return found.map(CustomerService::toResponse);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(Long id) {
        return toResponse(find(id));
    }

    /** Cliente pelo telefone digitado (qualquer formatação). */
    @Transactional(readOnly = true)
    public Optional<CustomerResponse> findByPhone(String phone) {
        String digits = PhoneNumbers.digits(phone);
        return digits == null ? Optional.empty() : customers.findByPhoneDigits(digits).map(CustomerService::toResponse);
    }

    @Transactional(readOnly = true)
    public CustomerDetailResponse detail(Long id) {
        Customer customer = find(id);
        List<Object[]> rows = orders.customerStats(id, OrderStatus.CANCELLED);
        long count = 0;
        BigDecimal total = BigDecimal.ZERO;
        Instant last = null;
        if (!rows.isEmpty()) {
            Object[] row = rows.get(0);
            count = row[0] == null ? 0 : ((Number) row[0]).longValue();
            total = row[1] == null ? BigDecimal.ZERO : (BigDecimal) row[1];
            last = (Instant) row[2];
        }
        BigDecimal average = count == 0 ? BigDecimal.ZERO
                : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        return new CustomerDetailResponse(toResponse(customer), count, Money.round(total), average, last);
    }

    @Transactional(readOnly = true)
    public List<OrderSummaryResponse> recentOrders(Long id, int limit) {
        return orders.findByCustomer(id, PageRequest.of(0, limit)).map(Mappers::toSummary).getContent();
    }

    /** Clientes que mais gastaram (pedidos cancelados não contam). */
    @Transactional(readOnly = true)
    public List<TopCustomer> topCustomers(int limit) {
        List<TopCustomer> top = new ArrayList<>();
        for (Object[] row : orders.topCustomers(OrderStatus.CANCELLED, PageRequest.of(0, limit))) {
            top.add(new TopCustomer(((Number) row[0]).longValue(), (String) row[1], ((Number) row[2]).longValue(),
                    Money.round((BigDecimal) row[3])));
        }
        return top;
    }

    // ------------------------------------------------------------------ escrita

    @Transactional
    public CustomerResponse create(CustomerRequest request, Long userId) {
        String phone = blankToNull(request.phone());
        String digits = requireValidPhone(phone);
        if (digits != null) {
            ensurePhoneFree(digits, null);
        }
        Customer customer = new Customer(cut(request.name().strip(), NAME_MAX), cut(phone, PHONE_MAX), digits,
                cut(blankToNull(request.address()), ADDRESS_MAX));
        customer.setNotes(blankToNull(request.notes()));
        customers.save(customer);
        audits.save(new AuditLog(userId, "CREATE_CUSTOMER", "Customer", String.valueOf(customer.getId()),
                "Cliente \"" + customer.getName() + "\" cadastrado"));
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request, Long userId) {
        Customer customer = find(id);
        String phone = blankToNull(request.phone());
        String digits = requireValidPhone(phone);
        if (digits != null) {
            ensurePhoneFree(digits, id);
        }
        customer.setName(cut(request.name().strip(), NAME_MAX));
        customer.setPhone(cut(phone, PHONE_MAX), digits);
        customer.setAddress(cut(blankToNull(request.address()), ADDRESS_MAX));
        customer.setNotes(blankToNull(request.notes()));
        customers.saveAndFlush(customer);
        audits.save(new AuditLog(userId, "UPDATE_CUSTOMER", "Customer", String.valueOf(id),
                "Cliente \"" + customer.getName() + "\" atualizado"));
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse setActive(Long id, boolean active, Long userId) {
        Customer customer = find(id);
        customer.setActive(active);
        customers.saveAndFlush(customer);
        audits.save(new AuditLog(userId, active ? "ACTIVATE_CUSTOMER" : "DEACTIVATE_CUSTOMER", "Customer",
                String.valueOf(id), "Cliente \"" + customer.getName() + "\" " + (active ? "reativado" : "desativado")));
        return toResponse(customer);
    }

    /** Só exclui quem nunca fez pedido; os demais devem ser desativados (o histórico de vendas é preservado). */
    @Transactional
    public void delete(Long id, Long userId) {
        Customer customer = find(id);
        long used = orders.countByCustomer(id);
        if (used > 0) {
            throw BusinessException.conflict("Este cliente tem " + used
                    + " pedido(s) e não pode ser excluído. Desative o cadastro, se não quiser mais usá-lo.");
        }
        customers.delete(customer);
        audits.save(new AuditLog(userId, "DELETE_CUSTOMER", "Customer", String.valueOf(id),
                "Cliente \"" + customer.getName() + "\" excluído"));
    }

    /**
     * Usado ao criar um pedido: devolve o cadastro do telefone informado (criando se for novo) ou {@code null} se
     * o pedido não tem um telefone utilizável. O endereço mais recente informado passa a ser o do cadastro.
     */
    @Transactional
    public Customer findOrCreateForOrder(String name, String phone, String address) {
        String digits = PhoneNumbers.digits(phone);
        if (digits == null) {
            return null;
        }
        String cleanName = cut(blankToNull(name), NAME_MAX);
        String cleanAddress = cut(blankToNull(address), ADDRESS_MAX);
        String placeholder = "Cliente " + digits;
        customers.insertIfAbsent(cleanName != null ? cleanName : placeholder, cut(phone.strip(), PHONE_MAX), digits,
                cleanAddress);
        Customer customer = customers.findByPhoneDigits(digits)
                .orElseThrow(() -> new BusinessException("Não foi possível registrar o cliente."));
        if (cleanName != null && placeholder.equals(customer.getName())) {
            customer.setName(cleanName);
        }
        if (cleanAddress != null && !cleanAddress.equals(customer.getAddress())) {
            customer.setAddress(cleanAddress);
        }
        return customer;
    }

    // ------------------------------------------------------------------ helpers

    private Customer find(Long id) {
        return customers.findById(id).orElseThrow(() -> BusinessException.notFound("Cliente não encontrado."));
    }

    /** Telefone preenchido precisa ter dígitos suficientes (DDD + número) para identificar o cliente. */
    private static String requireValidPhone(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = PhoneNumbers.digits(phone);
        if (digits == null) {
            throw new BusinessException("Informe o telefone com DDD (de 8 a 20 dígitos).");
        }
        return digits;
    }

    private void ensurePhoneFree(String digits, Long ownId) {
        customers.findByPhoneDigits(digits).ifPresent(other -> {
            if (!other.getId().equals(ownId)) {
                throw BusinessException.conflict("Já existe um cliente com este telefone: " + other.getName() + ".");
            }
        });
    }

    static CustomerResponse toResponse(Customer c) {
        return new CustomerResponse(c.getId(), c.getName(), c.getPhone(), c.getAddress(), c.getNotes(), c.isActive(),
                c.getCreatedAt());
    }

    /** Padrão LIKE em minúsculas com os curingas do usuário neutralizados (escape = barra invertida). */
    static String likePattern(String text) {
        String escaped = text.toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
