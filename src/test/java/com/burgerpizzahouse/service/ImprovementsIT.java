package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.burgerpizzahouse.domain.Category;
import com.burgerpizzahouse.domain.DiscountType;
import com.burgerpizzahouse.dto.CouponDtos.CouponRequest;
import com.burgerpizzahouse.dto.OrderDtos.ApprovalRequest;
import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.domain.PaymentMethod;
import com.burgerpizzahouse.domain.Role;
import com.burgerpizzahouse.dto.CatalogDtos.IngredientRequest;
import com.burgerpizzahouse.dto.CatalogDtos.ProductRequest;
import com.burgerpizzahouse.dto.CatalogDtos.RecipeLineRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderCreateRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderItemRequest;
import com.burgerpizzahouse.dto.UserDtos.UserCreateRequest;
import com.burgerpizzahouse.repository.OrderItemRepository;
import com.burgerpizzahouse.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Estorno, conversão de unidades, custo gravado no item e revogação de acesso. */
@SpringBootTest
@Transactional
class ImprovementsIT {

    @Autowired
    CheckoutService checkout;
    @Autowired
    jakarta.persistence.EntityManager entityManager;
    @Autowired
    CouponService coupons;
    @Autowired
    OrderService orders;
    @Autowired
    IngredientService ingredients;
    @Autowired
    ProductService products;
    @Autowired
    UserService userService;
    @Autowired
    UserRepository users;
    @Autowired
    OrderItemRepository orderItems;

    private Long adminId() {
        return users.findByEmailIgnoreCase(SeedService.ADMIN_EMAIL).orElseThrow().getId();
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " mas foi " + actual);
    }

    @Test
    void convertsRecipeUnitsFreezesCostAndRefundsPaidOrder() {
        String s = UUID.randomUUID().toString().substring(0, 6);
        var cheese = ingredients.create(new IngredientRequest("Queijo-" + s, "kg", BigDecimal.TEN,
                BigDecimal.ZERO, new BigDecimal("40")));
        var product = products.create(new ProductRequest("Pizza-" + s, null, new BigDecimal("50"), BigDecimal.ONE,
                Category.PIZZA, null, null, null, null,
                List.of(new RecipeLineRequest(cheese.id(), new BigDecimal("300"), "g"))));
        assertNumber("12", product.cost());

        var before = orders.cashClosing(null);
        var order = orders.create(adminId(), new OrderCreateRequest(null, null, null, OrderType.TAKEAWAY,
                PaymentMethod.PIX, List.of(new OrderItemRequest(product.id(), 1, null, null)), null, null, null));
        assertNumber("9.7", ingredients.get(cheese.id()).currentStock());
        var item = orderItems.findById(order.items().get(0).id()).orElseThrow();
        assertNumber("12", item.getUnitCost());

        orders.registerPayment(order.id(), null, adminId());
        orders.updateStatus(order.id(), OrderStatus.CANCELLED, adminId(), null, null, PaymentMethod.CASH);

        var refund = orders.findRefund(order.id()).orElseThrow();
        assertNumber("50", refund.amount());
        assertEquals(PaymentMethod.CASH, refund.method());
        var after = orders.cashClosing(null);
        assertNumber(before.totalReceived().toPlainString(), after.totalReceived());
        assertNumber(before.totalRefunded().add(new BigDecimal("50")).toPlainString(), after.totalRefunded());
    }

    @Test
    void operatorNeedsManagerForBigDiscountAndCancellingReturnsTheCoupon() {
        String s = UUID.randomUUID().toString().substring(0, 6);
        var product = products.create(new ProductRequest("Suco-" + s, null, new BigDecimal("100"), null,
                Category.DRINK, null, null, null, null, List.of()));
        var operator = userService.create(new UserCreateRequest("Operador", s + "@op.com", Role.OPERATOR, "senha123"));
        userService.create(new UserCreateRequest("Gerente", s + "@ger.com", Role.MANAGER, "senha123"));
        var coupon = coupons.create(new CouponRequest("VOLTA" + s, null, DiscountType.FIXED, BigDecimal.TEN, null, 1,
                null, true), adminId());
        var items = List.of(new OrderItemRequest(product.id(), 1, null, null));

        var tooMuch = new OrderCreateRequest(null, null, null, OrderType.TAKEAWAY, PaymentMethod.PIX, items,
                new BigDecimal("50"), null, null);
        assertThrows(BusinessException.class, () -> orders.create(operator.id(), tooMuch));
        var approved = new OrderCreateRequest(null, null, null, OrderType.TAKEAWAY, PaymentMethod.PIX, items,
                new BigDecimal("50"), null, null, coupon.code(), new ApprovalRequest(s + "@ger.com", "senha123"));
        var order = checkout.create(operator.id(), approved, "127.0.0.1");
        assertNumber("40", order.total());

        orders.updateStatus(order.id(), OrderStatus.CANCELLED, operator.id());
        entityManager.clear(); // o contador é alterado direto no banco
        coupons.requireUsable(coupon.code()); // o único uso voltou a ficar disponível
    }

    @Test
    void deactivationAndPasswordChangeRevokeSessions() {
        var created = userService.create(new UserCreateRequest("Temporário",
                UUID.randomUUID() + "@teste.com", Role.OPERATOR, "senha123"));
        int version = users.findById(created.id()).orElseThrow().getTokenVersion();

        userService.resetPassword(adminId(), created.id(), "outra123");
        userService.setActive(adminId(), created.id(), false);

        var user = users.findById(created.id()).orElseThrow();
        assertEquals(version + 2, user.getTokenVersion());
        assertEquals(false, user.isActive());
        assertThrows(BusinessException.class, () -> userService.setActive(adminId(), adminId(), false));
    }
}
