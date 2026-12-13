package com.burgerpizzahouse.domain;

/** Motivo de uma linha do livro-razão de estoque. */
public enum StockReason {
    ORDER,
    ORDER_CANCEL,
    MANUAL_ADD,
    MANUAL_REMOVE,
    /** Entrada de mercadoria registrada em Compras. */
    PURCHASE
}
