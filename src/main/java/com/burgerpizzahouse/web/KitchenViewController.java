package com.burgerpizzahouse.web;

import com.burgerpizzahouse.domain.OrderStatus;
import com.burgerpizzahouse.security.AppUserDetails;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.KitchenService;
import com.burgerpizzahouse.service.OrderService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Painel da cozinha (KDS): a equipe avança os pedidos de etapa; a tela se atualiza sozinha via htmx. */
@Controller
public class KitchenViewController {

    private final KitchenService kitchen;
    private final OrderService orders;

    public KitchenViewController(KitchenService kitchen, OrderService orders) {
        this.kitchen = kitchen;
        this.orders = orders;
    }

    @GetMapping("/kitchen")
    public String page(Model model) {
        model.addAttribute("board", kitchen.board());
        return "kitchen/board";
    }

    /** Só o quadro (resposta do polling do htmx). */
    @GetMapping("/kitchen/board")
    public String board(Model model) {
        model.addAttribute("board", kitchen.board());
        return "kitchen/board :: board";
    }

    @PostMapping("/kitchen/{id:\\d+}/advance")
    public String advance(@PathVariable Long id, @RequestParam OrderStatus status,
                          @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        if (status == OrderStatus.CANCELLED) {
            redirect.addFlashAttribute("error", "Cancelamentos são feitos na tela do pedido, com o motivo.");
            return "redirect:/kitchen";
        }
        try {
            orders.updateStatus(id, status, me.getId());
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/kitchen";
    }
}
