package com.burgerpizzahouse.service;

import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.domain.Role;
import com.burgerpizzahouse.domain.User;
import com.burgerpizzahouse.dto.OrderDtos.ApprovalRequest;
import com.burgerpizzahouse.repository.UserRepository;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * O que cada perfil pode fazer sozinho. Acima disso, um gerente ou administrador aprova digitando e-mail e senha
 * no próprio pedido. Cupons não contam no limite: quem os cria já é gerente.
 */
@Service
public class ApprovalPolicy {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final LoginThrottleService throttle;
    private final BigDecimal operatorMax;
    private final BigDecimal managerMax;

    public ApprovalPolicy(UserRepository users, PasswordEncoder encoder, LoginThrottleService throttle,
                          @Value("${app.discount.operator-max-percent:10}") BigDecimal operatorMax,
                          @Value("${app.discount.manager-max-percent:100}") BigDecimal managerMax) {
        this.users = users;
        this.encoder = encoder;
        this.throttle = throttle;
        this.operatorMax = operatorMax;
        this.managerMax = managerMax;
    }

    /** Desconto manual máximo do perfil, em % do subtotal dos itens. */
    public BigDecimal maxDiscountPercent(Role role) {
        return switch (role) {
            case ADMIN -> BigDecimal.valueOf(100);
            case MANAGER -> managerMax;
            case OPERATOR -> operatorMax;
        };
    }

    public boolean discountAllowed(Role role, BigDecimal discount, BigDecimal subtotal) {
        return discount.signum() <= 0
                || discount.multiply(BigDecimal.valueOf(100)).compareTo(subtotal.multiply(maxDiscountPercent(role))) <= 0;
    }

    /** Operador só cancela sozinho o que ainda não foi pago nem entrou em preparo. */
    public boolean cancelNeedsApproval(Role role, OrderStatus status, boolean paid) {
        return role == Role.OPERATOR && (paid || status.isPreparedOrLater());
    }

    /** E-mail de quem aprovou, ou {@code null} se o desconto está no limite do próprio usuário. */
    public String checkDiscount(Long userId, BigDecimal discount, BigDecimal subtotal, ApprovalRequest approval,
                                String clientIp) {
        if (discount.signum() <= 0) {
            return null;
        }
        Role role = roleOf(userId);
        if (discountAllowed(role, discount, subtotal)) {
            return null;
        }
        User approver = approve(approval, clientIp, "Desconto acima de "
                + maxDiscountPercent(role).stripTrailingZeros().toPlainString() + "% precisa da aprovação de um gerente.");
        if (!discountAllowed(approver.getRole(), discount, subtotal)) {
            throw forbidden("O desconto passa do limite de quem está aprovando.");
        }
        return approver.getEmail();
    }

    /** E-mail de quem aprovou, ou {@code null} se não precisava de aprovação. */
    public String checkCancel(Long userId, OrderStatus status, boolean paid, ApprovalRequest approval,
                              String clientIp) {
        if (!cancelNeedsApproval(roleOf(userId), status, paid)) {
            return null;
        }
        return approve(approval, clientIp,
                "Cancelar um pedido pago ou já em preparo precisa da aprovação de um gerente.").getEmail();
    }

    private Role roleOf(Long userId) {
        return users.findById(userId).map(User::getRole).orElse(Role.OPERATOR);
    }

    private User approve(ApprovalRequest approval, String clientIp, String required) {
        if (approval == null || approval.email() == null || approval.email().isBlank()
                || approval.password() == null || approval.password().isEmpty()) {
            throw forbidden(required);
        }
        String email = approval.email().strip();
        String ip = clientIp == null ? "" : clientIp;
        if (throttle.isLocked(email, ip)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas. Tente novamente em alguns minutos.");
        }
        User user = users.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || !encoder.matches(approval.password(), user.getPasswordHash())) {
            throttle.registerFailure(email, ip);
            throw forbidden("E-mail ou senha do gerente incorretos.");
        }
        if (!user.isActive() || user.getRole() == Role.OPERATOR) {
            throw forbidden("Este usuário não pode aprovar.");
        }
        return user;
    }

    private static BusinessException forbidden(String message) {
        return new BusinessException(HttpStatus.FORBIDDEN, message);
    }
}
