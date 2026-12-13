package com.burgerpizzahouse.web;

import com.burgerpizzahouse.dto.PurchasingDtos.SupplierRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.SupplierResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.SupplierService;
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
public class SupplierViewController {

    private final SupplierService suppliers;

    public SupplierViewController(SupplierService suppliers) {
        this.suppliers = suppliers;
    }

    @GetMapping("/suppliers")
    public String list(Model model) {
        model.addAttribute("suppliers", suppliers.list(false));
        return "suppliers/list";
    }

    @GetMapping("/suppliers/new")
    public String newForm(Model model) {
        model.addAttribute("v", Map.of());
        model.addAttribute("supplierId", null);
        return "suppliers/form";
    }

    @PostMapping("/suppliers")
    public String create(@RequestParam Map<String, String> params, @AuthenticationPrincipal AppUserDetails me,
                         Model model, RedirectAttributes redirect) {
        return save(null, params, me, model, redirect);
    }

    @GetMapping("/suppliers/{id:\\d+}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        SupplierResponse supplier;
        try {
            supplier = suppliers.get(id);
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/suppliers";
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("name", supplier.name());
        values.put("phone", supplier.phone() == null ? "" : supplier.phone());
        values.put("email", supplier.email() == null ? "" : supplier.email());
        values.put("notes", supplier.notes() == null ? "" : supplier.notes());
        model.addAttribute("v", values);
        model.addAttribute("supplierId", id);
        return "suppliers/form";
    }

    @PostMapping("/suppliers/{id:\\d+}")
    public String update(@PathVariable Long id, @RequestParam Map<String, String> params,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        return save(id, params, me, model, redirect);
    }

    @PostMapping("/suppliers/{id:\\d+}/active")
    public String setActive(@PathVariable Long id, @RequestParam boolean active,
                            @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            suppliers.setActive(id, active, me.getId());
            redirect.addFlashAttribute("success", active ? "Fornecedor reativado." : "Fornecedor desativado.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/suppliers";
    }

    @PostMapping("/suppliers/{id:\\d+}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        try {
            suppliers.delete(id, me.getId());
            redirect.addFlashAttribute("success", "Fornecedor excluído.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/suppliers";
    }

    private String save(Long id, Map<String, String> params, AppUserDetails me, Model model,
                        RedirectAttributes redirect) {
        FormParams form = new FormParams(params);
        String name = form.required("name", "Informe o nome do fornecedor.");
        if (form.ok()) {
            SupplierRequest request = new SupplierRequest(name, form.text("phone"), form.text("email"),
                    form.text("notes"));
            try {
                SupplierResponse saved = id == null ? suppliers.create(request, me.getId())
                        : suppliers.update(id, request, me.getId());
                redirect.addFlashAttribute("success", "Fornecedor \"" + saved.name() + "\" salvo com sucesso.");
                return "redirect:/suppliers";
            } catch (BusinessException e) {
                form.error(e.getMessage());
            }
        }
        model.addAttribute("errors", form.errors());
        model.addAttribute("v", params);
        model.addAttribute("supplierId", id);
        return "suppliers/form";
    }
}
