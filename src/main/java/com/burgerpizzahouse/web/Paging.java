package com.burgerpizzahouse.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.ui.Model;
import org.springframework.web.util.UriComponentsBuilder;

/** Dados de paginação para os templates (links preservam os filtros; valores sempre codificados). */
final class Paging {

    /** Teto só para o cálculo do deslocamento não estourar com ?page=999999999. */
    static final int MAX_PAGE = 100_000;

    private Paging() {
    }

    static int clamp(int page) {
        return Math.max(0, Math.min(page, MAX_PAGE));
    }

    /** {@code filters} só com os parâmetros preenchidos; {@code page} base 0 (omitido na primeira página). */
    static String href(String path, Map<String, Object> filters, int page) {
        Map<String, Object> vars = new LinkedHashMap<>(filters);
        if (page > 0) {
            vars.put("page", page);
        }
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(path);
        vars.keySet().forEach(name -> builder.queryParam(name, "{" + name + "}"));
        return builder.encode().buildAndExpand(vars).toUriString();
    }

    static void fill(Model model, String path, Map<String, Object> filters, int page, int totalPages, long total,
                     int size, int shown) {
        model.addAttribute("total", total);
        model.addAttribute("pageNumber", page + 1);
        model.addAttribute("totalPages", Math.max(1, totalPages));
        model.addAttribute("firstShown", shown == 0 ? 0 : (long) page * size + 1);
        model.addAttribute("lastShown", (long) page * size + shown);
        model.addAttribute("prevHref", page > 0 ? href(path, filters, page - 1) : null);
        model.addAttribute("nextHref", page + 1 < totalPages ? href(path, filters, page + 1) : null);
    }
}
