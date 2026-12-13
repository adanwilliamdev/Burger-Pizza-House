package com.burgerpizzahouse.web;

import com.burgerpizzahouse.config.AppProperties;
import com.burgerpizzahouse.dto.ReportDtos.SalesReport;
import com.burgerpizzahouse.service.BusinessException;
import com.burgerpizzahouse.service.ReportService;
import com.burgerpizzahouse.service.ReportService.OrderExportRow;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Relatórios de vendas e exportação de pedidos em CSV (abre direto no Excel em português). */
@Controller
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class ReportViewController {

    private final ReportService reports;
    private final AppProperties props;

    public ReportViewController(ReportService reports, AppProperties props) {
        this.reports = reports;
        this.props = props;
    }

    @GetMapping("/reports")
    public String sales(@RequestParam(name = "start_date", required = false)
                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                        @RequestParam(name = "end_date", required = false)
                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                        Model model, RedirectAttributes redirect) {
        SalesReport report;
        try {
            report = reports.sales(startDate, endDate);
        } catch (BusinessException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/reports";
        }
        model.addAttribute("r", report);
        model.addAttribute("hasSales", report.orders() > 0);
        return "reports/sales";
    }

    @GetMapping("/reports/orders.csv")
    public void ordersCsv(@RequestParam(name = "start_date", required = false)
                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                          @RequestParam(name = "end_date", required = false)
                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                          HttpServletResponse response) throws IOException {
        List<OrderExportRow> rows;
        try {
            rows = reports.exportOrders(startDate, endDate);
        } catch (BusinessException e) {
            response.sendError(e.getStatus().value(), e.getMessage());
            return;
        }
        LocalDate[] period = reports.normalizePeriod(startDate, endDate);
        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition",
                "attachment; filename=\"pedidos-" + period[0] + "-a-" + period[1] + ".csv\"");
        DateTimeFormatter when = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(props.zone());
        PrintWriter out = response.getWriter();
        out.write('\uFEFF'); // BOM: o Excel reconhece os acentos
        out.write("Número;Data;Cliente;Telefone;Tipo;Status;Pagamento;Pago;Subtotal;Desconto;Taxa de entrega;Total;Cupom\r\n");
        for (OrderExportRow r : rows) {
            out.write(String.join(";",
                    String.valueOf(r.number()), when.format(r.createdAt()), cell(r.customerName()),
                    cell(r.customerPhone()), r.type().getLabel(), r.status().getLabel(),
                    r.paymentMethod().getLabel(), r.paid() ? "Sim" : "Não", money(r.subtotal()),
                    money(r.discount()), money(r.deliveryFee()), money(r.total()), cell(r.couponCode())));
            out.write("\r\n");
        }
        out.flush();
    }

    private static String money(BigDecimal value) {
        return value.toPlainString().replace('.', ',');
    }

    /**
     * Célula de CSV: aspas quando necessário e, contra injeção de fórmula no Excel, um apóstrofo à frente de texto
     * que começa com = + - @ (dados digitados por clientes não podem virar fórmula).
     */
    static String cell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String text = value;
        char first = text.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            text = "'" + text;
        }
        if (text.contains(";") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            text = "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
