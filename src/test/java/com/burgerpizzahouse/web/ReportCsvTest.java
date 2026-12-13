package com.burgerpizzahouse.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Células do CSV exportado: aspas quando preciso e proteção contra fórmulas do Excel. */
class ReportCsvTest {

    @Test
    void plainTextIsKeptAndNullIsEmpty() {
        assertEquals("Maria", ReportViewController.cell("Maria"));
        assertEquals("", ReportViewController.cell(null));
    }

    @Test
    void separatorsAndQuotesAreEscaped() {
        assertEquals("\"Rua A; nº 3\"", ReportViewController.cell("Rua A; nº 3"));
        assertEquals("\"Disse \"\"oi\"\"\"", ReportViewController.cell("Disse \"oi\""));
    }

    @Test
    void textThatLooksLikeAFormulaIsNeutralized() {
        assertEquals("'=1+1", ReportViewController.cell("=1+1"));
        assertEquals("'+55 38 99999-0000", ReportViewController.cell("+55 38 99999-0000"));
        assertEquals("'@soma", ReportViewController.cell("@soma"));
    }
}
