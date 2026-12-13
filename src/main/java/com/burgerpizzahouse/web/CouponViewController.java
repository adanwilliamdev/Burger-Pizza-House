package com.burgerpizzahouse.web;

import com.burgerpizzahouse.domain.DiscountType;
import com.burgerpizzahouse.dto.CouponDtos.CouponRequest;
import com.burgerpizzahouse.dto.CouponDtos.CouponResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.CouponService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class CouponViewController {

    private final CouponService coupons;

    public CouponViewController(CouponService coupons) {
        this.coupons = coupons;
    }

    @GetMapping("/coupons")
    public String list(Model model) {
        model.addAttribute("coupons", coupons.list());
        return "coupons/list";
    }

    @GetMapping("/coupons/new")
    public String newForm(Model model) {
        populate(model, Map.of("discountType", "PERCENT", "active", "true"), null);
        return "coupons/form";
    }

    @PostMapping("/coupons")
    public String create(@RequestParam Map<String, String> params, @AuthenticationPrincipal AppUserDetails me,
                         Model model, RedirectAttributes redirect) {
        return save(null, params, me, model, redirect);
    }

    @GetMapping("/coupons/{id:\\d+}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        CouponResponse c;
        try {
            c = coupons.get(id);
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/coupons";
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("code", c.code());
        values.put("description", c.description() == null ? "" : c.description());
        values.put("discountType", c.discountType().name());
        values.put("discountValue", c.discountValue().toPlainString());
        values.put("minOrder", c.minOrder().signum() == 0 ? "" : c.minOrder().toPlainString());
        values.put("maxUses", c.maxUses() == null ? "" : String.valueOf(c.maxUses()));
        values.put("validUntil", c.validUntil() == null ? "" : c.validUntil().toString());
        values.put("active", String.valueOf(c.active()));
        populate(model, values, id);
        return "coupons/form";
    }

    @PostMapping("/coupons/{id:\\d+}")
    public String update(@PathVariable Long id, @RequestParam Map<String, String> params,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        return save(id, params, me, model, redirect);
    }

    @PostMapping("/coupons/{id:\\d+}/active")
    public String setActive(@PathVariable Long id, @RequestParam boolean active,
                            @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            coupons.setActive(id, active, me.getId());
            redirect.addFlashAttribute("success", active ? "Cupom ativado." : "Cupom desativado.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/coupons";
    }

    @PostMapping("/coupons/{id:\\d+}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        try {
            coupons.delete(id, me.getId());
            redirect.addFlashAttribute("success", "Cupom excluído.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/coupons";
    }

    private String save(Long id, Map<String, String> params, AppUserDetails me, Model model,
                        RedirectAttributes redirect) {
        FormParams form = new FormParams(params);
        String code = form.required("code", "Informe o código do cupom.");
        BigDecimal value = form.decimal("discountValue", "o valor do desconto", true);
        BigDecimal minOrder = form.decimal("minOrder", "o pedido mínimo", false);
        Integer maxUses = form.integer("maxUses", "o limite de usos");
        LocalDate validUntil = form.date("validUntil", "a validade", false);
        DiscountType type = null;
        try {
            type = DiscountType.valueOf(String.valueOf(form.text("discountType")));
        } catch (IllegalArgumentException e) {
            form.error("Escolha o tipo de desconto.");
        }
        if (code != null && !code.matches("^[A-Za-z0-9_-]{1,40}$")) {
            form.error("Use só letras, números, hífen ou sublinhado no código (até 40 caracteres).");
        }
        if (value != null && value.signum() <= 0) {
            form.error("O desconto deve ser maior que zero.");
        }
        if (minOrder != null && minOrder.signum() < 0) {
            form.error("O pedido mínimo não pode ser negativo.");
        }
        if (maxUses != null && maxUses < 1) {
            form.error("O limite de usos deve ser ao menos 1.");
        }
        if (form.ok()) {
            CouponRequest request = new CouponRequest(code, form.text("description"), type, value, minOrder, maxUses,
                    validUntil, form.bool("active"));
            try {
                CouponResponse saved = id == null ? coupons.create(request, me.getId())
                        : coupons.update(id, request, me.getId());
                redirect.addFlashAttribute("success", "Cupom " + saved.code() + " salvo com sucesso.");
                return "redirect:/coupons";
            } catch (BusinessException e) {
                form.error(e.getMessage());
            }
        }
        model.addAttribute("errors", form.errors());
        populate(model, params, id);
        return "coupons/form";
    }

    private void populate(Model model, Map<String, String> values, Long id) {
        model.addAttribute("v", values);
        model.addAttribute("couponId", id);
        model.addAttribute("discountTypes", Arrays.asList(DiscountType.values()));
    }
}
