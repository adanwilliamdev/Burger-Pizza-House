package com.burgerpizzahouse.web;

import com.burgerpizzahouse.domain.ExpenseCategory;
import com.burgerpizzahouse.dto.FinanceDtos.ExpenseRequest;
import com.burgerpizzahouse.dto.FinanceDtos.ExpenseResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.ExpenseService;
import com.burgerpizzahouse.service.ExpenseService.ExpenseFilter;
import com.burgerpizzahouse.service.ExpenseService.View;
import com.burgerpizzahouse.service.FinanceService;
import com.burgerpizzahouse.service.SupplierService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Financeiro: resultado do mês (/finance) e contas a pagar (/expenses). Só ADMIN e MANAGER. */
@Controller
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class FinanceViewController {

    private static final int PAGE_SIZE = 20;

    private final FinanceService finance;
    private final ExpenseService expenses;
    private final SupplierService suppliers;

    public FinanceViewController(FinanceService finance, ExpenseService expenses, SupplierService suppliers) {
        this.finance = finance;
        this.expenses = expenses;
        this.suppliers = suppliers;
    }

    @GetMapping("/finance")
    public String summary(@RequestParam(required = false) String month, Model model) {
        YearMonth target = null;
        if (month != null && !month.isBlank()) {
            try {
                target = YearMonth.parse(month.strip());
            } catch (DateTimeParseException e) {
                model.addAttribute("error", "Mês inválido; mostrando o mês atual.");
            }
        }
        var summary = finance.summary(target);
        model.addAttribute("s", summary);
        model.addAttribute("monthValue", summary.month().toString());
        model.addAttribute("prevMonth", summary.month().minusMonths(1).toString());
        model.addAttribute("nextMonth", summary.month().plusMonths(1).toString());
        model.addAttribute("hasRevenue", summary.revenue().signum() > 0);
        return "finance/summary";
    }

    // ------------------------------------------------------------------ despesas

    @GetMapping("/expenses")
    public String list(@RequestParam(required = false) View view,
                       @RequestParam(required = false) ExpenseCategory category,
                       @RequestParam(name = "start_date", required = false)
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                       @RequestParam(name = "end_date", required = false)
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        View selected = view == null ? View.OPEN : view;
        ExpenseFilter filter = new ExpenseFilter(selected, category, startDate, endDate);
        int current = Paging.clamp(page);
        Page<ExpenseResponse> result = expenses.list(filter, current, PAGE_SIZE);
        if (result.isEmpty() && result.getTotalElements() > 0) {
            current = (int) ((result.getTotalElements() - 1) / PAGE_SIZE);
            result = expenses.list(filter, current, PAGE_SIZE);
        }
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("view", selected.name());
        if (category != null) {
            filters.put("category", category.name());
        }
        if (startDate != null) {
            filters.put("start_date", startDate.toString());
        }
        if (endDate != null) {
            filters.put("end_date", endDate.toString());
        }
        model.addAttribute("expenses", result.getContent());
        model.addAttribute("totals", expenses.openTotals());
        model.addAttribute("views", Arrays.asList(View.values()));
        model.addAttribute("expenseCategories", Arrays.asList(ExpenseCategory.values()));
        model.addAttribute("filterView", selected);
        model.addAttribute("filterCategory", category);
        model.addAttribute("filterStart", startDate);
        model.addAttribute("filterEnd", endDate);
        Paging.fill(model, "/expenses", filters, current, result.getTotalPages(), result.getTotalElements(),
                PAGE_SIZE, result.getNumberOfElements());
        return "expenses/list";
    }

    @GetMapping("/expenses/new")
    public String newForm(Model model) {
        populateForm(model, Map.of("dueDate", LocalDate.now().toString(), "installments", "1"), null);
        return "expenses/form";
    }

    @PostMapping("/expenses")
    public String create(@RequestParam Map<String, String> params, @AuthenticationPrincipal AppUserDetails me,
                         Model model, RedirectAttributes redirect) {
        return save(null, params, me, model, redirect);
    }

    @GetMapping("/expenses/{id:\\d+}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        ExpenseResponse e;
        try {
            e = expenses.get(id);
        } catch (BusinessException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/expenses";
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("description", e.description());
        values.put("category", e.category().name());
        values.put("amount", e.amount().toPlainString());
        values.put("dueDate", e.dueDate().toString());
        values.put("supplierId", e.supplierId() == null ? "" : String.valueOf(e.supplierId()));
        values.put("note", e.note() == null ? "" : e.note());
        populateForm(model, values, id);
        return "expenses/form";
    }

    @PostMapping("/expenses/{id:\\d+}")
    public String update(@PathVariable Long id, @RequestParam Map<String, String> params,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        return save(id, params, me, model, redirect);
    }

    @PostMapping("/expenses/{id:\\d+}/pay")
    public String pay(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            expenses.pay(id, me.getId());
            redirect.addFlashAttribute("success", "Despesa marcada como paga.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/expenses";
    }

    @PostMapping("/expenses/{id:\\d+}/reopen")
    public String reopen(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        try {
            expenses.reopen(id, me.getId());
            redirect.addFlashAttribute("success", "Pagamento desfeito: a despesa voltou para \"a pagar\".");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/expenses?view=PAID";
    }

    @PostMapping("/expenses/{id:\\d+}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        try {
            expenses.delete(id, me.getId());
            redirect.addFlashAttribute("success", "Despesa excluída.");
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/expenses";
    }

    private String save(Long id, Map<String, String> params, AppUserDetails me, Model model,
                        RedirectAttributes redirect) {
        FormParams form = new FormParams(params);
        String description = form.required("description", "Informe a descrição da despesa.");
        BigDecimal amount = form.decimal("amount", "o valor", true);
        LocalDate dueDate = form.date("dueDate", "o vencimento", true);
        Integer installments = id == null ? form.integer("installments", "as parcelas") : null;
        ExpenseCategory category = null;
        String rawCategory = form.text("category");
        if (rawCategory == null) {
            form.error("Escolha a categoria.");
        } else {
            try {
                category = ExpenseCategory.valueOf(rawCategory);
            } catch (IllegalArgumentException e) {
                form.error("Categoria inválida.");
            }
        }
        if (amount != null && amount.signum() <= 0) {
            form.error("O valor deve ser maior que zero.");
        }
        if (installments != null && (installments < 1 || installments > 36)) {
            form.error("O número de parcelas deve ser de 1 a 36.");
        }
        if (form.ok()) {
            ExpenseRequest request = new ExpenseRequest(description, category, amount, dueDate, form.id("supplierId"),
                    form.text("note"), id == null && form.bool("paid"), installments);
            try {
                if (id == null) {
                    List<ExpenseResponse> created = expenses.create(request, me.getId());
                    redirect.addFlashAttribute("success", created.size() == 1 ? "Despesa registrada."
                            : created.size() + " lançamentos mensais registrados.");
                } else {
                    expenses.update(id, request, me.getId());
                    redirect.addFlashAttribute("success", "Despesa atualizada.");
                }
                return "redirect:/expenses";
            } catch (BusinessException e) {
                form.error(e.getMessage());
            }
        }
        model.addAttribute("errors", form.errors());
        populateForm(model, params, id);
        return "expenses/form";
    }

    private void populateForm(Model model, Map<String, String> values, Long id) {
        model.addAttribute("v", values);
        model.addAttribute("expenseId", id);
        model.addAttribute("expenseCategories", Arrays.asList(ExpenseCategory.values()));
        model.addAttribute("supplierOptions", suppliers.list(true));
    }
}
