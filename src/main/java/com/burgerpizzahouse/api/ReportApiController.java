package com.burgerpizzahouse.api;

import com.burgerpizzahouse.dto.FinanceDtos.FinanceSummary;
import com.burgerpizzahouse.dto.ReportDtos.SalesReport;
import com.burgerpizzahouse.service.FinanceService;
import com.burgerpizzahouse.service.ReportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Relatórios gerenciais (ADMIN e MANAGER). */
@RestController
@RequestMapping("/api")
@Tag(name = "reports")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class ReportApiController {

    private final ReportService reports;
    private final FinanceService finance;

    public ReportApiController(ReportService reports, FinanceService finance) {
        this.reports = reports;
        this.finance = finance;
    }

    /** Vendas do período (padrão: do dia 1 do mês até hoje). */
    @GetMapping("/reports/sales")
    public SalesReport sales(
            @RequestParam(name = "start_date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,
            @RequestParam(name = "end_date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate) {
        return reports.sales(startDate, endDate);
    }

    /** Resultado gerencial e fluxo de caixa do mês (formato AAAA-MM; padrão: mês atual). */
    @GetMapping("/finance/summary")
    public FinanceSummary summary(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return finance.summary(month);
    }
}
