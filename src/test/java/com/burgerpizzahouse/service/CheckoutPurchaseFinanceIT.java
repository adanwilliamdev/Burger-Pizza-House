package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.burgerpizzahouse.domain.Category;
import com.burgerpizzahouse.domain.DiscountType;
import com.burgerpizzahouse.domain.ExpenseCategory;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.domain.PaymentMethod;
import com.burgerpizzahouse.dto.CatalogDtos.IngredientRequest;
import com.burgerpizzahouse.dto.CatalogDtos.ProductRequest;
import com.burgerpizzahouse.dto.CatalogDtos.RecipeLineRequest;
import com.burgerpizzahouse.dto.CouponDtos.CouponRequest;
import com.burgerpizzahouse.dto.FinanceDtos.ExpenseRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderCreateRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderItemRequest;
import com.burgerpizzahouse.dto.OrderDtos.OrderResponse;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseItemRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseRequest;
import com.burgerpizzahouse.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Cupom + cliente no checkout, compras que repõem estoque e custo, e despesas parceladas. */
@SpringBootTest
class CheckoutPurchaseFinanceIT {

    @Autowired
    CheckoutService checkout;
    @Autowired
    CouponService coupons;
    @Autowired
    CustomerService customers;
    @Autowired
    PurchaseService purchases;
    @Autowired
    ExpenseService expenses;
    @Autowired
    IngredientService ingredients;
    @Autowired
    ProductService products;
    @Autowired
    UserRepository users;

    record Item(Long ingredientId, Long productId) {
    }

    private Long adminId() {
        return users.findByEmailIgnoreCase(SeedService.ADMIN_EMAIL).orElseThrow().getId();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 6);
    }

    private static String randomPhone() {
        return "38" + (100_000_000 + ThreadLocalRandom.current().nextInt(899_999_999));
    }

    private Item item(String price, String stock) {
        String s = suffix();
        var ingredient = ingredients.create(new IngredientRequest("Ing-" + s, "un", new BigDecimal(stock),
                BigDecimal.ZERO, BigDecimal.ONE));
        var product = products.create(new ProductRequest("Prod-" + s, null, new BigDecimal(price), null,
                Category.HAMBURGUER, null, null, null, null,
                List.of(new RecipeLineRequest(ingredient.id(), BigDecimal.ONE, "un"))));
        return new Item(ingredient.id(), product.id());
    }

    private OrderCreateRequest order(Long productId, String phone, String couponCode) {
        return new OrderCreateRequest("Cliente Teste", phone, null, OrderType.TAKEAWAY, PaymentMethod.PIX,
                List.of(new OrderItemRequest(productId, 1, null, List.of())), null, null, null, couponCode);
    }

    private CouponRequest coupon(String code, DiscountType type, String value, String minOrder, Integer maxUses) {
        return new CouponRequest(code, null, type, new BigDecimal(value),
                minOrder == null ? null : new BigDecimal(minOrder), maxUses, null, true);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " mas foi " + actual);
    }

    // ------------------------------------------------------------------ checkout

    @Test
    void couponDiscountsTheOrderAndTheCustomerIsRegisteredOnce() {
        String code = "TESTE" + suffix();
        coupons.create(coupon(code, DiscountType.PERCENT, "10", null, null), adminId());
        Item item = item("100.00", "10");
        String phone = randomPhone();

        OrderResponse first = checkout.create(adminId(), order(item.productId(), phone, code.toLowerCase()));
        assertMoney("90", first.total());
        assertMoney("10", first.discount());
        assertEquals(code.toUpperCase(), first.couponCode()); // o código é gravado em maiúsculas
        assertNotNull(first.customerId());

        OrderResponse second = checkout.create(adminId(), order(item.productId(), "(" + phone.substring(0, 2) + ") "
                + phone.substring(2), null));
        assertEquals(first.customerId(), second.customerId());
        assertMoney("100", second.total());
        assertTrue(customers.findByPhone(phone).isPresent());
    }

    @Test
    void couponBelowMinimumOrderRollsEverythingBack() {
        String code = "MIN" + suffix();
        coupons.create(coupon(code, DiscountType.FIXED, "5", "500", null), adminId());
        Item item = item("100.00", "10");

        assertThrows(BusinessException.class, () -> checkout.create(adminId(), order(item.productId(), null, code)));
        assertMoney("10", ingredients.get(item.ingredientId()).currentStock());
    }

    @Test
    void couponWithUsageLimitStopsAfterTheLastUse() {
        String code = "UNICO" + suffix();
        coupons.create(coupon(code, DiscountType.FIXED, "5", null, 1), adminId());
        Item item = item("100.00", "10");

        checkout.create(adminId(), order(item.productId(), null, code));
        assertThrows(BusinessException.class, () -> checkout.create(adminId(), order(item.productId(), null, code)));
        assertMoney("9", ingredients.get(item.ingredientId()).currentStock());
    }

    @Test
    void unknownCouponIsRefusedBeforeTouchingStock() {
        Item item = item("100.00", "10");
        assertThrows(BusinessException.class,
                () -> checkout.create(adminId(), order(item.productId(), null, "NAOEXISTE" + suffix())));
        assertMoney("10", ingredients.get(item.ingredientId()).currentStock());
    }

    // -------------------------------------------------------------------- compras

    @Test
    void purchaseAddsStockUpdatesAverageCostAndCreatesExpense() {
        var ingredient = ingredients.create(new IngredientRequest("Compra-" + suffix(), "un", new BigDecimal("10"),
                BigDecimal.ZERO, new BigDecimal("2.00")));

        var saved = purchases.create(new PurchaseRequest(null, null, "NF-1", null,
                List.of(new PurchaseItemRequest(ingredient.id(), new BigDecimal("10"), new BigDecimal("4.00"))),
                true, null, false), adminId());

        assertMoney("40", saved.total());
        var after = ingredients.get(ingredient.id());
        assertMoney("20", after.currentStock());
        assertMoney("3", after.costPerUnit());
        var open = expenses.openTotals();
        assertTrue(open.openTotal().compareTo(new BigDecimal("40")) >= 0);
    }

    @Test
    void purchaseWithInvalidItemChangesNothing() {
        var ingredient = ingredients.create(new IngredientRequest("Compra-" + suffix(), "un", new BigDecimal("10"),
                BigDecimal.ZERO, BigDecimal.ONE));

        assertThrows(BusinessException.class, () -> purchases.create(new PurchaseRequest(null, null, null, null,
                List.of(new PurchaseItemRequest(ingredient.id(), new BigDecimal("5"), BigDecimal.ONE),
                        new PurchaseItemRequest(-1L, new BigDecimal("5"), BigDecimal.ONE)),
                false, null, false), adminId()));
        assertMoney("10", ingredients.get(ingredient.id()).currentStock());
    }

    // ------------------------------------------------------------------- despesas

    @Test
    void recurringExpenseCreatesOneEntryPerMonth() {
        LocalDate first = LocalDate.of(2030, 1, 31);
        var created = expenses.create(new ExpenseRequest("Aluguel " + suffix(), ExpenseCategory.RENT,
                new BigDecimal("1500.00"), first, null, null, false, 3), adminId());

        assertEquals(3, created.size());
        assertEquals(LocalDate.of(2030, 2, 28), created.get(1).dueDate());
        assertTrue(created.get(0).description().endsWith("(1/3)"));

        var paid = expenses.pay(created.get(0).id(), adminId());
        assertTrue(paid.paid());
        assertThrows(BusinessException.class, () -> expenses.pay(created.get(0).id(), adminId()));
    }
}
