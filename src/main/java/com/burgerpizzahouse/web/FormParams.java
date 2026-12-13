package com.burgerpizzahouse.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Leitura tolerante dos campos de um formulário HTML: texto sem espaços sobrando, números com vírgula ou ponto,
 * datas ISO. Os erros de conversão são acumulados (em português) para a tela mostrar todos de uma vez.
 */
final class FormParams {

    private final Map<String, String> params;
    private final List<String> errors = new ArrayList<>();

    FormParams(Map<String, String> params) {
        this.params = params;
    }

    Map<String, String> values() {
        return params;
    }

    List<String> errors() {
        return errors;
    }

    boolean ok() {
        return errors.isEmpty();
    }

    void error(String message) {
        errors.add(message);
    }

    /** Texto sem espaços nas pontas; {@code null} se vazio. */
    String text(String key) {
        String value = params.get(key);
        return value == null || value.isBlank() ? null : value.strip();
    }

    String required(String key, String message) {
        String value = text(key);
        if (value == null) {
            errors.add(message);
        }
        return value;
    }

    BigDecimal decimal(String key, String label, boolean required) {
        String value = text(key);
        if (value == null) {
            if (required) {
                errors.add("Informe " + label + ".");
            }
            return null;
        }
        try {
            return new BigDecimal(value.replace(',', '.'));
        } catch (NumberFormatException e) {
            errors.add("Valor inválido em " + label + ".");
            return null;
        }
    }

    LocalDate date(String key, String label, boolean required) {
        String value = text(key);
        if (value == null) {
            if (required) {
                errors.add("Informe " + label + ".");
            }
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            errors.add("Data inválida em " + label + ".");
            return null;
        }
    }

    Long id(String key) {
        return idOrNull(params.get(key));
    }

    Integer integer(String key, String label) {
        String value = text(key);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            errors.add("Número inválido em " + label + ".");
            return null;
        }
    }

    boolean bool(String key) {
        String value = text(key);
        return value != null && (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("on"));
    }

    static Long idOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
