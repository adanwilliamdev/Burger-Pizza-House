package com.burgerpizzahouse.service;

import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.domain.AuditLog;
import com.burgerpizzahouse.domain.Coupon;
import com.burgerpizzahouse.domain.DiscountType;
import com.burgerpizzahouse.dto.CouponDtos.CouponPreview;
import com.burgerpizzahouse.dto.CouponDtos.CouponRequest;
import com.burgerpizzahouse.dto.CouponDtos.CouponResponse;
import com.burgerpizzahouse.repository.AuditLogRepository;
import com.burgerpizzahouse.repository.CouponRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponService {

    private final CouponRepository coupons;
    private final AuditLogRepository audits;
    private final AppProperties props;

    public CouponService(CouponRepository coupons, AuditLogRepository audits, AppProperties props) {
        this.coupons = coupons;
        this.audits = audits;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<CouponResponse> list() {
        LocalDate today = LocalDate.now(props.zone());
        return coupons.findAllByOrderByActiveDescCodeAsc().stream().map(c -> toResponse(c, today)).toList();
    }

    @Transactional(readOnly = true)
    public CouponResponse get(Long id) {
        return toResponse(find(id), LocalDate.now(props.zone()));
    }

    @Transactional
    public CouponResponse create(CouponRequest request, Long userId) {
        String code = normalize(request.code());
        if (coupons.existsByCode(code)) {
            throw BusinessException.conflict("Já existe um cupom com o código " + code + ".");
        }
        Coupon coupon = new Coupon(code, request.discountType(), request.discountValue());
        apply(coupon, request);
        coupons.save(coupon);
        audits.save(new AuditLog(userId, "CREATE_COUPON", "Coupon", String.valueOf(coupon.getId()),
                "Cupom " + code + " criado"));
        return toResponse(coupon, LocalDate.now(props.zone()));
    }

    @Transactional
    public CouponResponse update(Long id, CouponRequest request, Long userId) {
        Coupon coupon = find(id);
        String code = normalize(request.code());
        if (coupons.existsByCodeAndIdNot(code, id)) {
            throw BusinessException.conflict("Já existe um cupom com o código " + code + ".");
        }
        coupon.setCode(code);
        coupon.setDiscountType(request.discountType());
        coupon.setDiscountValue(request.discountValue());
        apply(coupon, request);
        coupons.saveAndFlush(coupon);
        audits.save(new AuditLog(userId, "UPDATE_COUPON", "Coupon", String.valueOf(id), "Cupom " + code + " atualizado"));
        return toResponse(coupon, LocalDate.now(props.zone()));
    }

    @Transactional
    public CouponResponse setActive(Long id, boolean active, Long userId) {
        Coupon coupon = find(id);
        coupon.setActive(active);
        coupons.saveAndFlush(coupon);
        audits.save(new AuditLog(userId, active ? "ACTIVATE_COUPON" : "DEACTIVATE_COUPON", "Coupon",
                String.valueOf(id), "Cupom " + coupon.getCode() + (active ? " ativado" : " desativado")));
        return toResponse(coupon, LocalDate.now(props.zone()));
    }

    @Transactional
    public void delete(Long id, Long userId) {
        Coupon coupon = find(id);
        if (coupon.getUsedCount() > 0) {
            throw BusinessException.conflict("Este cupom já foi usado " + coupon.getUsedCount()
                    + " vez(es) e não pode ser excluído. Desative-o.");
        }
        coupons.delete(coupon);
        audits.save(new AuditLog(userId, "DELETE_COUPON", "Coupon", String.valueOf(id),
                "Cupom " + coupon.getCode() + " excluído"));
    }

    /**
     * Confere o cupom para o carrinho: {@code subtotal} são os itens; {@code manualDiscount} o desconto já dado à mão.
     * Nunca lança erro: devolve a mensagem para mostrar na tela.
     */
    @Transactional(readOnly = true)
    public CouponPreview preview(String code, BigDecimal subtotal, BigDecimal manualDiscount) {
        String normalized = normalize(code);
        if (normalized.isEmpty()) {
            return new CouponPreview(false, "", BigDecimal.ZERO);
        }
        try {
            Coupon coupon = requireUsable(normalized);
            assertMinOrder(coupon, subtotal);
            BigDecimal base = subtotal.subtract(Money.orZero(manualDiscount));
            BigDecimal discount = CouponMath.discount(coupon.getDiscountType(), coupon.getDiscountValue(), base);
            return new CouponPreview(true, "Cupom " + coupon.getCode() + ": desconto de " + Money.brl(discount)
                    + " aplicado ao finalizar.", discount);
        } catch (BusinessException e) {
            return new CouponPreview(false, e.getMessage(), BigDecimal.ZERO);
        }
    }

    /** Cupom válido agora (ativo, dentro da validade, com usos disponíveis) ou {@code null} se o código é vazio. */
    @Transactional(readOnly = true)
    public Coupon requireUsable(String code) {
        String normalized = normalize(code);
        if (normalized.isEmpty()) {
            return null;
        }
        Coupon coupon = coupons.findByCode(normalized)
                .orElseThrow(() -> new BusinessException("Cupom " + normalized + " não encontrado."));
        if (!coupon.isActive()) {
            throw new BusinessException("O cupom " + normalized + " está desativado.");
        }
        if (coupon.isExpired(LocalDate.now(props.zone()))) {
            throw new BusinessException("O cupom " + normalized + " expirou.");
        }
        if (coupon.isExhausted()) {
            throw new BusinessException("O cupom " + normalized + " já atingiu o limite de usos.");
        }
        return coupon;
    }

    public void assertMinOrder(Coupon coupon, BigDecimal subtotal) {
        if (subtotal.compareTo(coupon.getMinOrder()) < 0) {
            throw new BusinessException("O cupom " + coupon.getCode() + " exige pedido mínimo de "
                    + Money.brl(coupon.getMinOrder()) + ".");
        }
    }

    /** Consome um uso de forma atômica; false = esgotou enquanto o pedido era criado. */
    @Transactional
    public boolean consume(Long couponId) {
        return coupons.consumeUse(couponId) > 0;
    }

    private Coupon find(Long id) {
        return coupons.findById(id).orElseThrow(() -> BusinessException.notFound("Cupom não encontrado."));
    }

    private static void apply(Coupon coupon, CouponRequest request) {
        if (request.discountType() == DiscountType.PERCENT && request.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessException("O desconto percentual não pode passar de 100%.");
        }
        coupon.setDescription(request.description() == null || request.description().isBlank()
                ? null : request.description().strip());
        coupon.setMinOrder(Money.round(Money.orZero(request.minOrder())));
        coupon.setMaxUses(request.maxUses());
        coupon.setValidUntil(request.validUntil());
        coupon.setActive(request.active());
        coupon.setDiscountValue(Money.round(request.discountValue()));
    }

    static String normalize(String code) {
        return code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
    }

    private static CouponResponse toResponse(Coupon c, LocalDate today) {
        String status = !c.isActive() ? "Inativo" : c.isExpired(today) ? "Expirado" : c.isExhausted() ? "Esgotado" : "Ativo";
        String label = c.getDiscountType() == DiscountType.PERCENT
                ? c.getDiscountValue().stripTrailingZeros().toPlainString() + "%"
                : Money.brl(c.getDiscountValue());
        return new CouponResponse(c.getId(), c.getCode(), c.getDescription(), c.getDiscountType(), c.getDiscountValue(),
                c.getMinOrder(), c.getMaxUses(), c.getUsedCount(), c.getValidUntil(), c.isActive(), label, status);
    }
}
