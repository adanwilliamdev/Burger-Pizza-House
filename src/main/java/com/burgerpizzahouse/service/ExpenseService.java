package com.burgerpizzahouse.service;

import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Expense;
import com.burgerpizzahouse.domain.ExpenseCategory;
import com.burgerpizzahouse.dto.FinanceDtos.ExpenseRequest;
import com.burgerpizzahouse.dto.FinanceDtos.ExpenseResponse;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.ExpenseRepository;
import com.burgerpizzahouse.repository.SupplierRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Despesas e contas a pagar. */
@Service
public class ExpenseService {

    /** Situação usada no filtro da listagem. */
    public enum View {
        ALL("Todas"), OPEN("A pagar"), OVERDUE("Vencidas"), PAID("Pagas");

        private final String label;

        View(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public record ExpenseFilter(View view, ExpenseCategory category, LocalDate startDate, LocalDate endDate) {
    }

    /** Totais em aberto (cartões no topo da tela). Os valores nunca são nulos. */
    public record OpenTotals(BigDecimal openTotal, long openCount, BigDecimal overdueTotal, long overdueCount) {
    }

    private final ExpenseRepository expenses;
    private final SupplierRepository suppliers;
    private final AuditLogRepository audits;
    private final AppProperties props;

    public ExpenseService(ExpenseRepository expenses, SupplierRepository suppliers, AuditLogRepository audits,
                          AppProperties props) {
        this.expenses = expenses;
        this.suppliers = suppliers;
        this.audits = audits;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public Page<ExpenseResponse> list(ExpenseFilter filter, int page, int size) {
        LocalDate today = LocalDate.now(props.zone());
        View view = filter.view() == null ? View.ALL : filter.view();
        // A pagar: o que vence primeiro aparece primeiro; histórico: o mais recente primeiro.
        boolean urgentFirst = view == View.OPEN || view == View.OVERDUE;
        Sort sort = urgentFirst ? Sort.by(Sort.Order.asc("dueDate"), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("dueDate"), Sort.Order.desc("id"));
        return expenses.findAll(toSpecification(filter, view, today), PageRequest.of(Math.max(0, page), size, sort))
                .map(e -> toResponse(e, today));
    }

    @Transactional(readOnly = true)
    public ExpenseResponse get(Long id) {
        return toResponse(find(id), LocalDate.now(props.zone()));
    }

    @Transactional(readOnly = true)
    public OpenTotals openTotals() {
        LocalDate today = LocalDate.now(props.zone());
        return new OpenTotals(Money.round(Money.orZero(expenses.sumOpen())), expenses.countOpen(),
                Money.round(Money.orZero(expenses.sumOverdue(today))), expenses.countOverdue(today));
    }

    /** Cria a despesa; com {@code installments} > 1 cria uma por mês (a partir do vencimento informado). */
    @Transactional
    public List<ExpenseResponse> create(ExpenseRequest request, Long userId) {
        validateSupplier(request.supplierId());
        int count = request.installments() == null ? 1 : request.installments();
        if (count < 1 || count > 36) {
            throw new BusinessException("O número de parcelas deve ser de 1 a 36.");
        }
        LocalDate today = LocalDate.now(props.zone());
        List<ExpenseResponse> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String description = request.description().strip();
            if (count > 1) {
                description += " (" + (i + 1) + "/" + count + ")";
            }
            Expense expense = new Expense(description, request.category(), Money.round(request.amount()),
                    request.dueDate().plusMonths(i), userId);
            expense.setSupplierId(request.supplierId());
            expense.setNote(blankToNull(request.note()));
            if (i == 0 && request.paid()) {
                expense.markPaid(Instant.now());
            }
            expenses.save(expense);
            created.add(toResponse(expense, today));
        }
        audits.save(new AuditLog(userId, "CREATE_EXPENSE", "Expense", String.valueOf(created.get(0).id()),
                "Despesa \"" + request.description().strip() + "\" — " + count + " lançamento(s) de "
                        + Money.round(request.amount()).toPlainString()));
        return created;
    }

    @Transactional
    public ExpenseResponse update(Long id, ExpenseRequest request, Long userId) {
        Expense expense = find(id);
        validateSupplier(request.supplierId());
        expense.setDescription(request.description().strip());
        expense.setCategory(request.category());
        expense.setAmount(Money.round(request.amount()));
        expense.setDueDate(request.dueDate());
        expense.setSupplierId(request.supplierId());
        expense.setNote(blankToNull(request.note()));
        expenses.saveAndFlush(expense);
        audits.save(new AuditLog(userId, "UPDATE_EXPENSE", "Expense", String.valueOf(id),
                "Despesa \"" + expense.getDescription() + "\" atualizada"));
        return toResponse(expense, LocalDate.now(props.zone()));
    }

    @Transactional
    public ExpenseResponse pay(Long id, Long userId) {
        Expense expense = find(id);
        if (expense.isPaid()) {
            throw BusinessException.conflict("Esta despesa já foi paga.");
        }
        expense.markPaid(Instant.now());
        expenses.saveAndFlush(expense);
        audits.save(new AuditLog(userId, "PAY_EXPENSE", "Expense", String.valueOf(id),
                "Despesa \"" + expense.getDescription() + "\" paga — " + expense.getAmount().toPlainString()));
        return toResponse(expense, LocalDate.now(props.zone()));
    }

    /** Desfaz um pagamento lançado por engano. */
    @Transactional
    public ExpenseResponse reopen(Long id, Long userId) {
        Expense expense = find(id);
        if (!expense.isPaid()) {
            throw BusinessException.conflict("Esta despesa ainda não foi paga.");
        }
        expense.reopen();
        expenses.saveAndFlush(expense);
        audits.save(new AuditLog(userId, "REOPEN_EXPENSE", "Expense", String.valueOf(id),
                "Pagamento da despesa \"" + expense.getDescription() + "\" desfeito"));
        return toResponse(expense, LocalDate.now(props.zone()));
    }

    @Transactional
    public void delete(Long id, Long userId) {
        Expense expense = find(id);
        expenses.delete(expense);
        audits.save(new AuditLog(userId, "DELETE_EXPENSE", "Expense", String.valueOf(id),
                "Despesa \"" + expense.getDescription() + "\" excluída"));
    }

    private Expense find(Long id) {
        return expenses.findById(id).orElseThrow(() -> BusinessException.notFound("Despesa não encontrada."));
    }

    private void validateSupplier(Long supplierId) {
        if (supplierId != null && !suppliers.existsById(supplierId)) {
            throw BusinessException.notFound("Fornecedor não encontrado.");
        }
    }

    private Specification<Expense> toSpecification(ExpenseFilter filter, View view, LocalDate today) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.category() != null) {
                predicates.add(cb.equal(root.get("category"), filter.category()));
            }
            switch (view) {
                case OPEN -> predicates.add(cb.isFalse(root.<Boolean>get("paid")));
                case PAID -> predicates.add(cb.isTrue(root.<Boolean>get("paid")));
                case OVERDUE -> {
                    predicates.add(cb.isFalse(root.<Boolean>get("paid")));
                    predicates.add(cb.lessThan(root.<LocalDate>get("dueDate"), today));
                }
                default -> { /* todas */ }
            }
            if (filter.startDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("dueDate"), filter.startDate()));
            }
            if (filter.endDate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<LocalDate>get("dueDate"), filter.endDate()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static ExpenseResponse toResponse(Expense e, LocalDate today) {
        return new ExpenseResponse(e.getId(), e.getDescription(), e.getCategory(), e.getAmount(), e.getDueDate(),
                e.isPaid(), e.getPaidAt(), e.isOverdue(today), e.getSupplierId(), e.getPurchaseId(), e.getNote());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
