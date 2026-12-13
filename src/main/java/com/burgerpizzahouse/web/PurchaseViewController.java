package com.burgerpizzahouse.web;

import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseItemRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseRequest;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseResponse;
import com.burgerpizzahouse.dto.PurchasingDtos.PurchaseSummaryResponse;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.IngredientService;
import com.burgerpizzahouse.service.PurchaseService;
import com.burgerpizzahouse.service.SupplierService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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

/** Compras de mercadoria (entrada de estoque). A tela tem linhas fixas, então funciona sem JavaScript. */
@Controller
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class PurchaseViewController {

    /** Quantidade de linhas de item no formulário. */
    static final int ROWS = 10;
    private static final int PAGE_SIZE = 20;

    private final PurchaseService purchases;
    private final SupplierService suppliers;
    private final IngredientService ingredients;

    public PurchaseViewController(PurchaseService purchases, SupplierService suppliers, IngredientService ingredients) {
        this.purchases = purchases;
        this.suppliers = suppliers;
        this.ingredients = ingredients;
    }

    @GetMapping("/purchases")
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        int current = Paging.clamp(page);
        Page<PurchaseSummaryResponse> result = purchases.list(current, PAGE_SIZE);
        if (result.isEmpty() && result.getTotalElements() > 0) {
            current = (int) ((result.getTotalElements() - 1) / PAGE_SIZE);
            result = purchases.list(current, PAGE_SIZE);
        }
        model.addAttribute("purchases", result.getContent());
        Paging.fill(model, "/purchases", Map.of(), current, result.getTotalPages(), result.getTotalElements(),
                PAGE_SIZE, result.getNumberOfElements());
        return "purchases/list";
    }

    @GetMapping("/purchases/{id:\\d+}")
    public String detail(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            model.addAttribute("purchase", purchases.get(id));
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/purchases";
        }
        return "purchases/detail";
    }

    @GetMapping("/purchases/new")
    public String newForm(Model model) {
        populate(model, Map.of());
        return "purchases/form";
    }

    @PostMapping("/purchases")
    public String create(@RequestParam Map<String, String> params, @AuthenticationPrincipal AppUserDetails me,
                         Model model, RedirectAttributes redirect) {
        FormParams form = new FormParams(params);
        Long supplierId = form.id("supplierId");
        LocalDate purchasedOn = form.date("purchasedOn", "a data da compra", false);
        LocalDate dueDate = form.date("dueDate", "o vencimento", false);

        List<PurchaseItemRequest> items = new ArrayList<>();
        for (int i = 0; i < ROWS; i++) {
            String ingredient = form.text("ingredient_" + i);
            String quantity = form.text("quantity_" + i);
            String unitCost = form.text("unitCost_" + i);
            if (ingredient == null && quantity == null && unitCost == null) {
                continue; // linha em branco
            }
            String label = "o item " + (i + 1);
            Long ingredientId = FormParams.idOrNull(ingredient);
            BigDecimal qty = form.decimal("quantity_" + i, "a quantidade d" + label, true);
            BigDecimal cost = form.decimal("unitCost_" + i, "o custo d" + label, true);
            if (ingredientId == null) {
                form.error("Escolha o ingrediente d" + label + ".");
            }
            if (form.ok()) {
                items.add(new PurchaseItemRequest(ingredientId, qty, cost));
            }
        }
        if (form.ok() && items.isEmpty()) {
            form.error("Informe ao menos um item da compra.");
        }
        if (form.ok()) {
            try {
                PurchaseResponse saved = purchases.create(new PurchaseRequest(supplierId, purchasedOn,
                        form.text("invoiceNumber"), form.text("note"), items, form.bool("createExpense"), dueDate,
                        form.bool("paid")), me.getId());
                redirect.addFlashAttribute("success", "Compra #" + saved.id() + " registrada: estoque atualizado.");
                return "redirect:/purchases/" + saved.id();
            } catch (BusinessException e) {
                form.error(e.getMessage());
            }
        }
        model.addAttribute("errors", form.errors());
        populate(model, params);
        return "purchases/form";
    }

    private void populate(Model model, Map<String, String> values) {
        model.addAttribute("v", values);
        model.addAttribute("rows", java.util.stream.IntStream.range(0, ROWS).boxed().toList());
        model.addAttribute("supplierOptions", suppliers.list(true));
        model.addAttribute("ingredientOptions", ingredients.list(false));
    }
}
