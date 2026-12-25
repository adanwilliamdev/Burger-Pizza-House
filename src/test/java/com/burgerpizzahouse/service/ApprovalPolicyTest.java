package com.burgerpizzahouse.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.Role;
import com.burgerpizzahouse.repository.UserRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class ApprovalPolicyTest {

    private final ApprovalPolicy policy = new ApprovalPolicy(mock(UserRepository.class), mock(PasswordEncoder.class),
            mock(LoginThrottleService.class), BigDecimal.TEN, BigDecimal.valueOf(100));

    @Test
    void operatorDiscountIsLimitedByPercent() {
        BigDecimal subtotal = new BigDecimal("80.00");
        assertTrue(policy.discountAllowed(Role.OPERATOR, new BigDecimal("8.00"), subtotal));
        assertFalse(policy.discountAllowed(Role.OPERATOR, new BigDecimal("8.01"), subtotal));
        assertTrue(policy.discountAllowed(Role.MANAGER, subtotal, subtotal));
    }

    @Test
    void operatorNeedsApprovalToCancelPaidOrPreparedOrders() {
        assertFalse(policy.cancelNeedsApproval(Role.OPERATOR, OrderStatus.PENDING, false));
        assertTrue(policy.cancelNeedsApproval(Role.OPERATOR, OrderStatus.PENDING, true));
        assertTrue(policy.cancelNeedsApproval(Role.OPERATOR, OrderStatus.PREPARING, false));
        assertFalse(policy.cancelNeedsApproval(Role.MANAGER, OrderStatus.READY, true));
    }
}
