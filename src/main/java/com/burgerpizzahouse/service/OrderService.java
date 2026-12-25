package com.burgerpizzahouse.service;

import com.burgerpizzahouse.repository.CouponRepository;
import com.burgerpizzahouse.dto.OrderDtos.ApprovalRequest;
import java.util.TreeSet;
import java.util.Optional;
import com.burgerpizzahouse.dto.OrderDtos.RefundResponse;
import com.burgerpizzahouse.repository.RefundRepository;
import com.burgerpizzahouse.domain.User;
import com.burgerpizzahouse.domain.Refund;
import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Category;
import com.burgerpizzahouse.domain.Ingredient;
import com.burgerpizzahouse.domain.Order;
import com.burgerpizzahouse.domain.OrderItem;
import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.domain.PaymentMethod;
import com.burgerpizzahouse.domain.Product;
import com.burgerpizzahouse.domain.ProductIngredient;
import com.burgerpizzahouse.domain.StockMovement;
import com.burgerpizzahouse.domain.StockReason;
import com.burgerpizzahouse.dto.OrderDtos.CashClosingResponse;
import com.burgerpizzahouse.dto.OrderDtos.MethodTotal;
import com.burgerpizzahouse.dto.OrderDtos.OrderCreateRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderItemRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderResponse;
import com.burgerpizzahouse.dto.OrderDtos.OrderSummaryResponse;
import com.burgerpizzahouse.dto.OrderDtos.StockShortage;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.IngredientRepository;
import com.burgerpizzahouse.repository.OrderRepository;
import com.burgerpizzahouse.repository.ProductIngredientRepository;
import com.burgerpizzahouse.repository.ProductRepository;
import com.burgerpizzahouse.repository.StockMovementRepository;
import com.burgerpizzahouse.repository.UserRepository;
import com.burgerpizzahouse.service.StockCalculator.RecipeEntry;
import com.burgerpizzahouse.service.StockCalculator.Shortage;
import com.burgerpizzahouse.service.StockCalculator.UnitLine;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de negócio de pedidos.
 *
 * <p>Garantias:
 * <ul>
 *   <li>Estoque nunca é vendido além do saldo, mesmo com pedidos simultâneos: as linhas de
 *       {@code ingredients} são travadas (SELECT ... FOR UPDATE, sempre em ordem de id para evitar
 *       deadlock) ANTES de validar o saldo.</li>
 *   <li>Número do pedido sequencial e sem repetição (advisory lock da transação + índice único).</li>
 *   <li>Cancelar um pedido devolve ao estoque exatamente o que ele consumiu (livro-razão
 *       {@code stock_movements}), uma única vez.</li>
 *   <li>Tudo (pedido, itens, baixa, movimentos, auditoria) numa única transação.</li>
 * </ul>
 */
@Service
public class OrderService {

    /** Chave arbitrária (constante) do advisory lock que serializa a geração do número do pedido. */
    private static final String ORDER_NUMBER_LOCK_SQL = "select pg_advisory_xact_lock(726001)";

    private final OrderRepository orders;
    private final ProductRepository products;
    private final ProductIngredientRepository recipeLines;
    private final IngredientRepository ingredients;
    private final StockMovementRepository movements;
    private final AuditLogRepository audits;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;
    private final AppProperties props;
    private final RefundRepository refunds;
    private final ApprovalPolicy approvals;
    private final CouponRepository coupons;

    public OrderService(OrderRepository orders, ProductRepository products, ProductIngredientRepository recipeLines,
                        IngredientRepository ingredients, StockMovementRepository movements,
                        AuditLogRepository audits, UserRepository users, JdbcTemplate jdbc,
                        ApplicationEventPublisher events, AppProperties props,
                        RefundRepository refunds, ApprovalPolicy approvals, CouponRepository coupons) {
        this.orders = orders;
        this.products = products;
        this.recipeLines = recipeLines;
        this.ingredients = ingredients;
        this.movements = movements;
        this.audits = audits;
        this.users = users;
        this.jdbc = jdbc;
        this.events = events;
        this.props = props;
        this.refunds = refunds;
        this.approvals = approvals;
        this.coupons = coupons;
    }

    // ------------------------------------------------------------------ consulta

    /** Filtros da listagem. {@code query} casa com o número do pedido (com ou sem #) ou com parte do nome do cliente. */
    public record OrderFilter(OrderStatus status, OrderType type, LocalDate startDate, LocalDate endDate,
                              String query) {
    }

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    /** Página completa (com itens), para a API. O total vem junto ({@link Page#getTotalElements()}). */
    @Transactional(readOnly = true)
    public Page<OrderResponse> list(OrderFilter filter, int limit, long offset) {
        return orders.findAll(toSpecification(filter), new OffsetBasedPageRequest(offset, limit, NEWEST_FIRST))
                .map(Mappers::toResponse);
    }

    /** Página resumida (sem itens), para a tela de pedidos. */
    @Transactional(readOnly = true)
    public Page<OrderSummaryResponse> listSummaries(OrderFilter filter, int limit, long offset) {
        return orders.findAll(toSpecification(filter), new OffsetBasedPageRequest(offset, limit, NEWEST_FIRST))
                .map(Mappers::toSummary);
    }

    private Specification<Order> toSpecification(OrderFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.type() != null) {
                predicates.add(cb.equal(root.get("type"), filter.type()));
            }
            if (filter.startDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"),
                        filter.startDate().atStartOfDay(props.zone()).toInstant()));
            }
            if (filter.endDate() != null) {
                predicates.add(cb.lessThan(root.<Instant>get("createdAt"),
                        filter.endDate().plusDays(1).atStartOfDay(props.zone()).toInstant()));
            }
            String text = filter.query() == null ? "" : filter.query().strip();
            if (!text.isEmpty()) {
                String escaped = text.toLowerCase()
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                Predicate byName = cb.like(cb.lower(root.<String>get("customerName")), "%" + escaped + "%", '\\');
                String digits = text.startsWith("#") ? text.substring(1).strip() : text;
                if (digits.matches("\\d{1,9}")) {
                    predicates.add(cb.or(cb.equal(root.<Integer>get("number"), Integer.parseInt(digits)), byName));
                } else {
                    predicates.add(byName);
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        Order order = orders.findWithUserById(id)
                .orElseThrow(() -> BusinessException.notFound("Pedido não encontrado."));
        return Mappers.toResponse(order);
    }

    // ------------------------------------------------------------------- criação

    @Transactional
    public OrderResponse create(Long userId, OrderCreateRequest data) {
        return create(userId, data, null);
    }

    /** {@code clientIp} entra no bloqueio por tentativas quando há senha de gerente para conferir. */
    @Transactional
    public OrderResponse create(Long userId, OrderCreateRequest data, String clientIp) {
        if (data.items() == null || data.items().isEmpty()) {
            throw new BusinessException("O pedido precisa ter ao menos um item");
        }

        // --- produtos: 1 query para todos os itens
        Set<Long> productIds = new LinkedHashSet<>();
        for (OrderItemRequest item : data.items()) {
            productIds.add(item.productId());
        }
        Map<Long, Product> byId = new HashMap<>();
        for (Product p : products.findAllById(productIds)) {
            byId.put(p.getId(), p);
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        List<OrderItem> items = new ArrayList<>();
        List<List<Product>> flavorsByItem = new ArrayList<>(); // todos os sabores de cada item, para o custo
        // consumo de estoque por produto (fracionado no meio a meio) e produtos cujas receitas serão lidas
        List<UnitLine> unitLines = new ArrayList<>();
        Set<Long> recipeProductIds = new LinkedHashSet<>(productIds);
        for (OrderItemRequest item : data.items()) {
            Product product = byId.get(item.productId());
            if (product == null) {
                throw BusinessException.notFound("Produto não encontrado");
            }
            if (!product.isActive()) {
                throw new BusinessException("Produto \"" + product.getName() + "\" não está mais disponível");
            }
            List<Product> otherFlavors = resolveFlavors(product, item.halfFlavors());

            // Meio a meio: o preço é o do sabor mais caro (regra comum em pizzarias).
            BigDecimal unitPrice = product.getPrice();
            for (Product flavor : otherFlavors) {
                unitPrice = unitPrice.max(flavor.getPrice());
            }
            BigDecimal totalPrice = Money.round(unitPrice.multiply(BigDecimal.valueOf(item.quantity())));
            subtotal = Money.round(subtotal.add(totalPrice));
            items.add(new OrderItem(product, item.quantity(), unitPrice, totalPrice,
                    blankToNull(item.notes()), otherFlavors.stream().map(Product::getName).toList()));

            List<Product> allFlavors = new ArrayList<>(otherFlavors);
            allFlavors.add(0, product);
            flavorsByItem.add(allFlavors);

            // Estoque: cada sabor consome (quantidade / nº de sabores) da própria receita.
            BigDecimal share = BigDecimal.valueOf(item.quantity());
            if (!otherFlavors.isEmpty()) {
                share = share.divide(BigDecimal.valueOf(otherFlavors.size() + 1L), 6, RoundingMode.HALF_UP);
            }
            unitLines.add(new UnitLine(product.getId(), share));
            for (Product flavor : otherFlavors) {
                unitLines.add(new UnitLine(flavor.getId(), share));
                recipeProductIds.add(flavor.getId());
            }
        }

        BigDecimal discount = Money.round(Money.orZero(data.discount()));
        BigDecimal deliveryFee = Money.round(Money.orZero(data.deliveryFee()));
        if (discount.compareTo(subtotal) > 0) {
            throw new BusinessException("O desconto não pode ser maior que o subtotal do pedido");
        }
        String approvedBy = approvals.checkDiscount(userId, discount, subtotal, data.approval(), clientIp);
        BigDecimal total = Money.round(subtotal.subtract(discount).add(deliveryFee));

        // --- estoque: trava os ingredientes, converte as unidades, soma por ingrediente e só então valida
        List<ProductIngredient> lines = recipeLines.findByProductIds(recipeProductIds);
        // Só o id aqui: ler qualquer outro dado antes do lock deixaria o saldo desatualizado em memória.
        Set<Long> ingredientIds = new TreeSet<>();
        lines.forEach(line -> ingredientIds.add(line.getIngredient().getId()));
        Map<Long, Ingredient> locked = lockIngredients(ingredientIds);

        Map<Long, List<RecipeEntry>> recipes = new HashMap<>();
        Map<Long, BigDecimal> recipeCosts = new HashMap<>();
        for (ProductIngredient line : lines) {
            Ingredient ingredient = locked.get(line.getIngredient().getId());
            if (!Units.compatible(line.getUnit(), ingredient.getUnit())) {
                throw new BusinessException("Corrija a receita de \"" + line.getProduct().getName() + "\": \""
                        + ingredient.getName() + "\" está em " + ingredient.getUnit() + " e a receita usa "
                        + line.getUnit() + ".");
            }
            BigDecimal quantity = Units.convert(line.getQuantity(), line.getUnit(), ingredient.getUnit());
            recipes.computeIfAbsent(line.getProduct().getId(), k -> new ArrayList<>())
                    .add(new RecipeEntry(ingredient.getId(), quantity));
            recipeCosts.merge(line.getProduct().getId(), quantity.multiply(ingredient.getCostPerUnit()),
                    BigDecimal::add);
        }
        // Custo do item: média dos sabores. Sabor sem receita usa o custo manual do produto.
        for (int i = 0; i < items.size(); i++) {
            List<Product> flavors = flavorsByItem.get(i);
            BigDecimal cost = BigDecimal.ZERO;
            for (Product flavor : flavors) {
                cost = cost.add(recipeCosts.getOrDefault(flavor.getId(), flavor.getCost()));
            }
            items.get(i).setUnitCost(cost.divide(BigDecimal.valueOf(flavors.size()), 4, RoundingMode.HALF_UP));
        }
        Map<Long, BigDecimal> required = StockCalculator.aggregateRequiredUnits(unitLines, recipes);

        Map<Long, BigDecimal> available = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        locked.forEach((id, ing) -> {
            available.put(id, ing.getCurrentStock());
            names.put(id, ing.getName());
        });
        List<Shortage> shortages = StockCalculator.findShortages(required, available, names);
        if (!shortages.isEmpty()) {
            // a exceção derruba a transação: o rollback libera os locks imediatamente
            throw new InsufficientStockException(shortages.stream()
                    .map(s -> new StockShortage(s.ingredientId(), s.ingredientName(), s.required(), s.available()))
                    .toList());
        }

        // --- número sequencial: o advisory lock vale até o commit/rollback
        jdbc.execute(ORDER_NUMBER_LOCK_SQL);
        Integer last = orders.findMaxNumber();
        int number = (last == null ? 0 : last) + 1;

        Order order = new Order(number, users.getReferenceById(userId));
        order.setCustomerName(blankToNull(data.customerName()));
        order.setCustomerPhone(blankToNull(data.customerPhone()));
        order.setCustomerAddress(blankToNull(data.customerAddress()));
        order.setType(data.type() == null ? OrderType.DELIVERY : data.type());
        order.setPaymentMethod(data.paymentMethod() == null ? PaymentMethod.CASH : data.paymentMethod());
        order.setStatus(OrderStatus.PENDING);
        order.setTotal(total);
        order.setDiscount(discount);
        order.setDeliveryFee(deliveryFee);
        order.setNote(blankToNull(data.note()));
        items.forEach(order::addItem);
        orders.save(order);

        for (Map.Entry<Long, BigDecimal> entry : required.entrySet()) {
            Ingredient ingredient = locked.get(entry.getKey());
            ingredient.setCurrentStock(ingredient.getCurrentStock().subtract(entry.getValue()));
            movements.save(new StockMovement(ingredient.getId(), order.getId(), userId,
                    entry.getValue().negate(), StockReason.ORDER));
        }

        audits.save(new AuditLog(userId, "CREATE_ORDER", "Order", String.valueOf(order.getId()),
                "Pedido #" + number + " criado — total " + total.toPlainString()
                        + (approvedBy == null ? "" : " — desconto de " + discount.toPlainString() + " aprovado por "
                        + approvedBy)));
        events.publishEvent(new DashboardChangedEvent());
        return Mappers.toResponse(order);
    }

    // ------------------------------------------------------------ mudança de status

    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus, Long userId) {
        return updateStatus(orderId, newStatus, userId, null, null);
    }

    /**
     * Muda o status. No cancelamento, {@code cancelReason} é obrigatório se o pedido já estava em preparo (ou
     * depois) e {@code returnToStock} decide o destino dos insumos: {@code true} devolve ao estoque; {@code false}
     * registra como perda (o estoque não é alterado). Se omitido, devolve apenas quando o pedido ainda não estava
     * em preparo.
     */
    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus, Long userId,
                                      String cancelReason, Boolean returnToStock) {
        return updateStatus(orderId, newStatus, userId, cancelReason, returnToStock, null);
    }

    /**
     * Como acima. Se o pedido cancelado já estava pago, o estorno do total é registrado na mesma transação;
     * {@code refundMethod} é a forma da devolução (padrão: a forma do pagamento).
     */
    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus, Long userId, String cancelReason,
                                      Boolean returnToStock, PaymentMethod refundMethod) {
        return updateStatus(orderId, newStatus, userId, cancelReason, returnToStock, refundMethod, null, null);
    }

    /** Como acima, com a aprovação de gerente exigida de operadores para certos cancelamentos. */
    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus, Long userId, String cancelReason,
                                      Boolean returnToStock, PaymentMethod refundMethod, ApprovalRequest approval,
                                      String clientIp) {
        // Relê o pedido com lock: dois "cancelar" simultâneos não podem devolver o estoque duas vezes.
        Order order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> BusinessException.notFound("Pedido não encontrado."));
        OrderStatus oldStatus = order.getStatus();

        if (!oldStatus.canTransitionTo(newStatus)) {
            throw BusinessException.conflict("Não é possível mudar o status de \"" + oldStatus.getLabel()
                    + "\" para \"" + newStatus.getLabel() + "\"");
        }

        String auditDetails = "Status alterado de " + oldStatus.name() + " para " + newStatus.name();
        order.setStatus(newStatus);
        if (newStatus == OrderStatus.CANCELLED) {
            String reason = blankToNull(cancelReason);
            boolean prepared = oldStatus.isPreparedOrLater();
            if (prepared && reason == null) {
                throw new BusinessException("Informe o motivo do cancelamento de um pedido que já estava em preparo.");
            }
            String approvedBy = approvals.checkCancel(userId, oldStatus, order.isPaid(), approval, clientIp);
            if (order.getCouponId() != null) {
                coupons.releaseUse(order.getCouponId()); // o cliente não perde o uso de um pedido que não houve
            }
            boolean giveBack = returnToStock != null ? returnToStock : !prepared;
            order.setCancelReason(reason);
            order.setStockReturned(giveBack);
            if (giveBack) {
                restoreStock(order, userId);
            }
            auditDetails += giveBack ? " (insumos devolvidos ao estoque)" : " (perda: insumos NÃO devolvidos)";
            if (reason != null) {
                auditDetails += " — motivo: " + reason;
            }
            if (approvedBy != null) {
                auditDetails += " — aprovado por " + approvedBy;
            }
            if (order.isPaid()) {
                PaymentMethod method = refundMethod == null ? order.getPaymentMethod() : refundMethod;
                refunds.save(new Refund(order.getId(), order.getTotal(), method, userId, Instant.now()));
                auditDetails += " — estorno de " + order.getTotal().toPlainString() + " (" + method.name() + ")";
            }
        }

        orders.saveAndFlush(order);
        audits.save(new AuditLog(userId, "UPDATE_ORDER_STATUS", "Order", String.valueOf(order.getId()), auditDetails));
        events.publishEvent(new DashboardChangedEvent());
        return Mappers.toResponse(order);
    }

    // ------------------------------------------------------------------- pagamento

    /**
     * Registra o pagamento. Em dinheiro, {@code amountReceived} (opcional; padrão = total) gera o troco; nas demais
     * formas o valor recebido é o próprio total.
     */
    @Transactional
    public OrderResponse registerPayment(Long orderId, BigDecimal amountReceived, Long userId) {
        Order order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> BusinessException.notFound("Pedido não encontrado."));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw BusinessException.conflict("Pedido cancelado não pode ser pago.");
        }
        if (order.isPaid()) {
            throw BusinessException.conflict("Este pedido já foi pago.");
        }
        BigDecimal received = order.getTotal();
        if (order.getPaymentMethod() == PaymentMethod.CASH && amountReceived != null) {
            received = Money.round(amountReceived);
            if (received.compareTo(order.getTotal()) < 0) {
                throw new BusinessException("O valor recebido é menor que o total do pedido.");
            }
        }
        order.markPaid(received, Instant.now());
        orders.saveAndFlush(order);
        audits.save(new AuditLog(userId, "REGISTER_PAYMENT", "Order", String.valueOf(order.getId()),
                "Pagamento (" + order.getPaymentMethod().name() + ") registrado — recebido " + received.toPlainString()
                        + ", troco " + order.change().toPlainString()));
        return Mappers.toResponse(order);
    }

    /** Fechamento de caixa do dia (fuso do negócio): recebido por forma de pagamento, a receber e cancelados. */
    @Transactional(readOnly = true)
    public CashClosingResponse cashClosing(LocalDate date) {
        LocalDate day = date == null ? LocalDate.now(props.zone()) : date;
        Instant from = day.atStartOfDay(props.zone()).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(props.zone()).toInstant();

        Map<PaymentMethod, BigDecimal> amounts = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, BigDecimal> refunded = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, Integer> counts = new EnumMap<>(PaymentMethod.class);
        BigDecimal received = BigDecimal.ZERO;
        BigDecimal totalRefunded = BigDecimal.ZERO;
        for (Order o : orders.findByPaidTrueAndPaidAtGreaterThanEqualAndPaidAtLessThan(from, to)) {
            // valor líquido: o que ficou no caixa (total), sem o troco devolvido
            amounts.merge(o.getPaymentMethod(), o.getTotal(), BigDecimal::add);
            counts.merge(o.getPaymentMethod(), 1, Integer::sum);
            received = received.add(o.getTotal());
        }
        // o estorno sai do caixa no dia em que foi feito, não no dia do pagamento
        for (Refund r : refunds.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to)) {
            refunded.merge(r.getMethod(), r.getAmount(), BigDecimal::add);
            totalRefunded = totalRefunded.add(r.getAmount());
        }
        List<MethodTotal> byMethod = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            if (counts.containsKey(method) || refunded.containsKey(method)) {
                BigDecimal out = refunded.getOrDefault(method, BigDecimal.ZERO);
                byMethod.add(new MethodTotal(method, counts.getOrDefault(method, 0),
                        Money.round(amounts.getOrDefault(method, BigDecimal.ZERO).subtract(out)), Money.round(out)));
            }
        }

        List<Order> receivable = orders.findByPaidFalseAndStatusNotAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                OrderStatus.CANCELLED, from, to);
        BigDecimal toReceive = BigDecimal.ZERO;
        for (Order o : receivable) {
            toReceive = toReceive.add(o.getTotal());
        }
        int cancelled = (int) orders.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                OrderStatus.CANCELLED, from, to);
        return new CashClosingResponse(day, byMethod, Money.round(received.subtract(totalRefunded)),
                Money.round(totalRefunded), Money.round(toReceive), receivable.size(), cancelled);
    }

    /** Estorno do pedido, se houver. */
    @Transactional(readOnly = true)
    public Optional<RefundResponse> findRefund(Long orderId) {
        return refunds.findByOrderId(orderId).map(r -> new RefundResponse(r.getAmount(), r.getMethod(),
                r.getUserId() == null ? null : users.findById(r.getUserId()).map(User::getName).orElse(null),
                r.getCreatedAt()));
    }

    /** Devolve ao estoque o que o pedido consumiu, conforme o livro-razão (só quando o cancelamento pede). */
    private void restoreStock(Order order, Long userId) {
        Map<Long, BigDecimal> consumed = new TreeMap<>();
        for (StockMovement m : movements.findByOrderIdAndReason(order.getId(), StockReason.ORDER)) {
            consumed.merge(m.getIngredientId(), m.getDelta().negate(), BigDecimal::add); // delta é negativo na saída
        }
        if (consumed.isEmpty()) {
            return; // pedido anterior ao livro-razão: não há o que devolver
        }
        Map<Long, Ingredient> locked = lockIngredients(consumed.keySet());
        for (Map.Entry<Long, BigDecimal> entry : consumed.entrySet()) {
            Ingredient ingredient = locked.get(entry.getKey());
            if (ingredient == null) {
                continue;
            }
            ingredient.setCurrentStock(ingredient.getCurrentStock().add(entry.getValue()));
            movements.save(new StockMovement(ingredient.getId(), order.getId(), userId,
                    entry.getValue(), StockReason.ORDER_CANCEL));
        }
    }

    /** Resolve os outros sabores (meio a meio / quartos) pelo nome. Só pizzas; até 3 sabores além do principal. */
    private List<Product> resolveFlavors(Product main, List<String> names) {
        if (names == null) {
            return List.of();
        }
        List<String> clean = names.stream().filter(n -> n != null && !n.isBlank()).map(String::strip).toList();
        if (clean.isEmpty()) {
            return List.of();
        }
        if (main.getCategory() != Category.PIZZA) {
            throw new BusinessException("Meio a meio só é permitido em pizzas (\"" + main.getName() + "\").");
        }
        if (clean.size() > 3) {
            throw new BusinessException("Uma pizza pode ter no máximo 4 sabores.");
        }
        Set<Long> seen = new java.util.HashSet<>();
        seen.add(main.getId());
        List<Product> flavors = new ArrayList<>();
        for (String name : clean) {
            Product flavor = products.findFirstByNameAndActiveTrue(name)
                    .orElseThrow(() -> new BusinessException("Sabor \"" + name + "\" não encontrado ou indisponível."));
            if (flavor.getCategory() != Category.PIZZA) {
                throw new BusinessException("\"" + name + "\" não é uma pizza.");
            }
            if (!seen.add(flavor.getId())) {
                throw new BusinessException("Sabor repetido no meio a meio: \"" + name + "\".");
            }
            flavors.add(flavor);
        }
        return flavors;
    }

    /** Trava as linhas na ordem do id (ordem fixa = sem deadlock entre pedidos concorrentes). */
    private Map<Long, Ingredient> lockIngredients(Set<Long> ids) {
        Map<Long, Ingredient> locked = new HashMap<>();
        if (ids.isEmpty()) {
            return locked;
        }
        for (Ingredient ingredient : ingredients.lockAllByIdOrdered(new ArrayList<>(ids))) {
            locked.put(ingredient.getId(), ingredient);
        }
        return locked;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
