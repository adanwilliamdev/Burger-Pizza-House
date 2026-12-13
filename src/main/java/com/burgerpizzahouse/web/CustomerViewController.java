package com.burgerpizzahouse.web;

import com.burgerpizzahouse.dto.CustomerDtos.CustomerRequest;
import com.burgerpizzahouse.dto.CustomerDtos.CustomerResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.CustomerService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Clientes: qualquer perfil consulta e cadastra; editar, desativar e excluir é com ADMIN e MANAGER. */
@Controller
public class CustomerViewController {

    private static final int PAGE_SIZE = 20;
    private static final int MAX_QUERY_LENGTH = 100;

    private final CustomerService customers;

    public CustomerViewController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping("/customers")
    public String list(@RequestParam(name = "q", required = false) String q,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        String query = q == null ? "" : q.strip();
        if (query.length() > MAX_QUERY_LENGTH) {
            query = query.substring(0, MAX_QUERY_LENGTH);
        }
        int current = Paging.clamp(page);
        Page<CustomerResponse> result = customers.list(query, current, PAGE_SIZE);
        if (result.isEmpty() && result.getTotalElements() > 0) {
            current = (int) ((result.getTotalElements() - 1) / PAGE_SIZE);
            result = customers.list(query, current, PAGE_SIZE);
        }
        Map<String, Object> filters = new LinkedHashMap<>();
        if (!query.isEmpty()) {
            filters.put("q", query);
        }
        model.addAttribute("customers", result.getContent());
        model.addAttribute("filterQuery", query);
        Paging.fill(model, "/customers", filters, current, result.getTotalPages(), result.getTotalElements(),
                PAGE_SIZE, result.getNumberOfElements());
        if (query.isEmpty() && current == 0) {
            model.addAttribute("topCustomers", customers.topCustomers(5));
        }
        return "customers/list";
    }

    @GetMapping("/customers/{id:\\d+}")
    public String detail(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            model.addAttribute("detail", customers.detail(id));
            model.addAttribute("orders", customers.recentOrders(id, 20));
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/customers";
        }
        return "customers/detail";
    }

    @GetMapping("/customers/new")
    public String newForm(Model model) {
        model.addAttribute("v", Map.of());
        model.addAttribute("customerId", null);
        return "customers/form";
    }

    @PostMapping("/customers")
    public String create(@RequestParam Map<String, String> params, @AuthenticationPrincipal AppUserDetails me,
                         Model model, RedirectAttributes redirect) {
        return save(null, params, me, model, redirect);
    }

    @GetMapping("/customers/{id:\\d+}/edit")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        CustomerResponse customer;
        try {
            customer = customers.get(id);
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/customers";
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("name", customer.name());
        values.put("phone", customer.phone() == null ? "" : customer.phone());
        values.put("address", customer.address() == null ? "" : customer.address());
        values.put("notes", customer.notes() == null ? "" : customer.notes());
        model.addAttribute("v", values);
        model.addAttribute("customerId", id);
        return "customers/form";
    }

    @PostMapping("/customers/{id:\\d+}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String update(@PathVariable Long id, @RequestParam Map<String, String> params,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        return save(id, params, me, model, redirect);
    }

    @PostMapping("/customers/{id:\\d+}/active")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String setActive(@PathVariable Long id, @RequestParam boolean active,
                            @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            customers.setActive(id, active, me.getId());
            redirect.addFlashAttribute("success", active ? "Cliente reativado." : "Cliente desativado.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/customers/" + id;
    }

    @PostMapping("/customers/{id:\\d+}/delete")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        try {
            customers.delete(id, me.getId());
            redirect.addFlashAttribute("success", "Cliente excluído.");
            return "redirect:/customers";
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/customers/" + id;
        }
    }

    private String save(Long id, Map<String, String> params, AppUserDetails me, Model model,
                        RedirectAttributes redirect) {
        FormParams form = new FormParams(params);
        String name = form.required("name", "Informe o nome do cliente.");
        if (form.ok()) {
            CustomerRequest request = new CustomerRequest(name, form.text("phone"), form.text("address"),
                    form.text("notes"));
            try {
                CustomerResponse saved = id == null ? customers.create(request, me.getId())
                        : customers.update(id, request, me.getId());
                redirect.addFlashAttribute("success", "Cliente \"" + saved.name() + "\" salvo com sucesso.");
                return "redirect:/customers/" + saved.id();
            } catch (BusinessException e) {
                form.error(e.getMessage());
            }
        }
        model.addAttribute("errors", form.errors());
        model.addAttribute("v", params);
        model.addAttribute("customerId", id);
        return "customers/form";
    }
}
