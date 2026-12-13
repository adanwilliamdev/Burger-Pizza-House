package com.burgerpizzahouse.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Conta a pagar / despesa. Pagar uma despesa grava a data do pagamento (regime de caixa no fluxo de caixa). */
@Entity
@Table(name = "expenses")
public class Expense extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpenseCategory category = ExpenseCategory.OTHER;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false)
    private boolean paid;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "supplier_id")
    private Long supplierId;

    @Column(name = "purchase_id")
    private Long purchaseId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(columnDefinition = "text")
    private String note;

    protected Expense() {
    }

    public Expense(String description, ExpenseCategory category, BigDecimal amount, LocalDate dueDate, Long userId) {
        this.description = description;
        this.category = category;
        this.amount = amount;
        this.dueDate = dueDate;
        this.userId = userId;
    }

    public void markPaid(Instant when) {
        this.paid = true;
        this.paidAt = when;
    }

    public void reopen() {
        this.paid = false;
        this.paidAt = null;
    }

    public boolean isOverdue(LocalDate today) {
        return !paid && dueDate.isBefore(today);
    }

    public Long getId() {
        return id;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public void setCategory(ExpenseCategory category) {
        this.category = category;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public boolean isPaid() {
        return paid;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Long getSupplierId() {
        return supplierId;
    }

    public void setSupplierId(Long supplierId) {
        this.supplierId = supplierId;
    }

    public Long getPurchaseId() {
        return purchaseId;
    }

    public void setPurchaseId(Long purchaseId) {
        this.purchaseId = purchaseId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
