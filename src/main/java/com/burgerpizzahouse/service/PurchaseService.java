package com.burgerpizzahouse.service;

import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Expense;
import com.burgerpizzahouse.domain.ExpenseCategory;
import com.burgerpizzahouse.domain.Ingredient;
import com.burgerpizzahouse.domain.Purchase;
import com.burgerpizzahouse.domain.PurchaseItem;
import com.burgerpizzahouse.domain.StockMovement;
import com.burgerpizzahouse.domain.StockReason;
import com.burgerpizzahouse.domain.Supplier;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseItemRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseItemResponse;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseResponse;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseSummaryResponse;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.ExpenseRepository;
import com.burgerpizzahouse.repository.IngredientRepository;
import com.burgerpizzahouse.repository.PurchaseRepository;
import com.burgerpizzahouse.repository.StockMovementRepository;
import com.burgerpizzahouse.repository.SupplierRepository;
import com.burgerpizzahouse.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compras de mercadoria. Registrar uma compra, numa única transação: soma ao estoque (linhas travadas em ordem de
 * id, como nos pedidos), atualiza o custo do ingrediente pela média ponderada, lança o livro-razão (PURCHASE) e,
 * se pedido, gera a conta a pagar.
 */
@Service
public class PurchaseService {

    private final PurchaseRepository purchases;
    private final SupplierRepository suppliers;
    private final IngredientRepository ingredients;
    private final StockMovementRepository movements;
    private final ExpenseRepository expenses;
    private final AuditLogRepository audits;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final AppProperties props;

    public PurchaseService(PurchaseRepository purchases, SupplierRepository suppliers, IngredientRepository ingredients,
                           StockMovementRepository movements, ExpenseRepository expenses, AuditLogRepository audits,
                           UserRepository users, ApplicationEventPublisher events, AppProperties props) {
        this.purchases = purchases;
        this.suppliers = suppliers;
        this.ingredients = ingredients;
        this.movements = movements;
        this.expenses = expenses;
        this.audits = audits;
        this.users = users;
        this.events = events;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public Page<PurchaseSummaryResponse> list(int page, int size) {
        return purchases.findPage(PageRequest.of(Math.max(0, page), size)).map(p -> new PurchaseSummaryResponse(
                p.getId(), p.getPurchasedOn(), p.getSupplier() == null ? null : p.getSupplier().getName(),
                p.getInvoiceNumber(), p.getTotal()));
    }

    @Transactional(readOnly = true)
    public PurchaseResponse get(Long id) {
        Purchase purchase = purchases.findWithDetailsById(id)
                .orElseThrow(() -> BusinessException.notFound("Compra não encontrada."));
        return toResponse(purchase);
    }

    @Transactional
    public PurchaseResponse create(PurchaseRequest request, Long userId) {
        if (request.items() == null || request.items().isEmpty()) {
            throw new BusinessException("Informe ao menos um item da compra.");
        }
        LocalDate today = LocalDate.now(props.zone());
        LocalDate date = request.purchasedOn() == null ? today : request.purchasedOn();
        if (date.isAfter(today)) {
            throw new BusinessException("A data da compra não pode ser futura.");
        }
        Supplier supplier = null;
        if (request.supplierId() != null) {
            supplier = suppliers.findById(request.supplierId())
                    .orElseThrow(() -> BusinessException.notFound("Fornecedor não encontrado."));
        }

        Set<Long> ids = new LinkedHashSet<>();
        for (PurchaseItemRequest item : request.items()) {
            if (item.ingredientId() == null || item.quantity() == null || item.unitCost() == null) {
                throw new BusinessException("Todos os itens precisam de ingrediente, quantidade e custo.");
            }
            if (item.quantity().signum() <= 0) {
                throw new BusinessException("A quantidade de cada item deve ser maior que zero.");
            }
            if (item.unitCost().signum() < 0) {
                throw new BusinessException("O custo por unidade não pode ser negativo.");
            }
            ids.add(item.ingredientId());
        }
        // Trava as linhas de ingredientes na ordem do id (sem deadlock com pedidos em andamento).
        Map<Long, Ingredient> locked = new HashMap<>();
        for (Ingredient ingredient : ingredients.lockAllByIdOrdered(ids)) {
            locked.put(ingredient.getId(), ingredient);
        }

        Purchase purchase = new Purchase(supplier, users.getReferenceById(userId), date);
        purchase.setInvoiceNumber(blankToNull(request.invoiceNumber()));
        purchase.setNote(blankToNull(request.note()));
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseItemRequest item : request.items()) {
            Ingredient ingredient = locked.get(item.ingredientId());
            if (ingredient == null) {
                throw BusinessException.notFound("Ingrediente não encontrado.");
            }
            BigDecimal quantity = item.quantity().setScale(4, RoundingMode.HALF_UP);
            BigDecimal unitCost = item.unitCost().setScale(4, RoundingMode.HALF_UP);
            if (quantity.signum() <= 0) {
                throw new BusinessException("A quantidade de \"" + ingredient.getName() + "\" é pequena demais.");
            }
            BigDecimal lineTotal = Money.round(quantity.multiply(unitCost));

            ingredient.setCostPerUnit(CostMath.weightedAverage(ingredient.getCurrentStock(),
                    ingredient.getCostPerUnit(), quantity, unitCost));
            ingredient.setCurrentStock(ingredient.getCurrentStock().add(quantity));
            movements.save(new StockMovement(ingredient.getId(), null, userId, quantity, StockReason.PURCHASE));

            purchase.addItem(new PurchaseItem(ingredient, quantity, unitCost, lineTotal));
            total = total.add(lineTotal);
        }
        purchase.setTotal(Money.round(total));
        purchases.save(purchase);

        if (request.createExpense() && purchase.getTotal().signum() > 0) {
            LocalDate due = request.dueDate() == null ? date : request.dueDate();
            String description = "Compra #" + purchase.getId() + (supplier == null ? "" : " — " + supplier.getName());
            Expense expense = new Expense(description, ExpenseCategory.INGREDIENTS, purchase.getTotal(), due, userId);
            expense.setSupplierId(supplier == null ? null : supplier.getId());
            expense.setPurchaseId(purchase.getId());
            if (request.paid()) {
                expense.markPaid(Instant.now());
            }
            expenses.save(expense);
        }

        audits.save(new AuditLog(userId, "CREATE_PURCHASE", "Purchase", String.valueOf(purchase.getId()),
                "Compra #" + purchase.getId() + " registrada — " + request.items().size() + " item(ns), total "
                        + purchase.getTotal().toPlainString()));
        events.publishEvent(new DashboardChangedEvent()); // alertas de estoque baixo mudaram
        return toResponse(purchase);
    }

    private static PurchaseResponse toResponse(Purchase p) {
        var items = p.getItems().stream().map(i -> new PurchaseItemResponse(i.getIngredient().getId(),
                i.getIngredient().getName(), i.getIngredient().getUnit(), i.getQuantity(), i.getUnitCost(),
                i.getTotalCost())).toList();
        Supplier s = p.getSupplier();
        return new PurchaseResponse(p.getId(), s == null ? null : s.getId(), s == null ? null : s.getName(),
                p.getInvoiceNumber(), p.getPurchasedOn(), p.getTotal(), p.getNote(), p.getUser().getName(),
                p.getCreatedAt(), items);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
