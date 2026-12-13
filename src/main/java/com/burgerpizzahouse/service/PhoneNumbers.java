package com.burgerpizzahouse.service;

/** Normalização de telefone: o cliente é reconhecido pelos dígitos, não pela formatação digitada. */
public final class PhoneNumbers {

    static final int MIN_DIGITS = 8;
    static final int MAX_DIGITS = 20;

    private PhoneNumbers() {
    }

    /**
     * Só os dígitos do telefone, ou {@code null} se não der para identificar alguém por ele (vazio, curto demais
     * ou longo demais). "(38) 99999-0000" e "38999990000" resultam na mesma chave.
     */
    public static String digits(String phone) {
        if (phone == null) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < phone.length(); i++) {
            char c = phone.charAt(i);
            if (c >= '0' && c <= '9') {
                out.append(c);
            }
        }
        int length = out.length();
        return length < MIN_DIGITS || length > MAX_DIGITS ? null : out.toString();
    }
}
