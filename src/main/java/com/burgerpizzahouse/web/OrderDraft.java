package com.burgerpizzahouse.web;

import java.util.Optional;
import java.util.List;
import java.util.ArrayList;
import com.burgerpizzahouse.domain.OrderType;
import com.burgerpizzahouse.domain.PaymentMethod;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

/** Rascunho do pedido em andamento (carrinho + dados do cliente), guardado na sessão do usuário. */
@Component
@SessionScope
public class OrderDraft implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Máximo de sabores além do principal (pizza de até 4 sabores, como na API). */
    public static final int MAX_OTHER_FLAVORS = 3;

    /** Um item do carrinho. O mesmo produto pode aparecer em várias linhas, cada uma com seus detalhes. */
    public static class Line implements Serializable {
        private static final long serialVersionUID = 1L;

        private final int id;
        private final long productId;
        private int quantity = 1;
        private String notes = "";
        private final List<Long> otherFlavors = new ArrayList<>();

        private Line(int id, long productId) {
            this.id = id;
            this.productId = productId;
        }

        public int getId() {
            return id;
        }

        public long getProductId() {
            return productId;
        }

        public int getQuantity() {
            return quantity;
        }

        public String getNotes() {
            return notes;
        }

        public void setNotes(String notes) {
            this.notes = notes == null ? "" : notes;
        }

        public List<Long> getOtherFlavors() {
            return otherFlavors;
        }

        /** Troca os outros sabores, ignorando repetidos, o próprio produto e o que passar do limite. */
        public void setOtherFlavors(List<Long> ids) {
            List<Long> clean = ids.stream().filter(f -> f != null && f != productId).distinct()
                    .limit(MAX_OTHER_FLAVORS).toList();
            otherFlavors.clear();
            otherFlavors.addAll(clean);
        }

        private boolean isPlain() {
            return notes.isBlank() && otherFlavors.isEmpty();
        }
    }

    private final List<Line> lines = new ArrayList<>();
    private int lastLineId;
    private String category = "";
    private String customerName = "";
    private String customerPhone = "";
    private String customerAddress = "";
    private OrderType type = OrderType.DELIVERY;
    private PaymentMethod paymentMethod = PaymentMethod.CASH;
    private String discount = "0";
    private String deliveryFee = "0";
    private String note = "";
    private String couponCode = "";

    public List<Line> getLines() {
        return lines;
    }

    /** Soma na linha sem detalhes do produto; se todas foram personalizadas, abre uma linha nova. */
    public void add(long productId) {
        lines.stream().filter(l -> l.productId == productId && l.isPlain()).findFirst()
                .ifPresentOrElse(l -> l.quantity++, () -> lines.add(new Line(++lastLineId, productId)));
    }

    public void changeQuantity(int lineId, int delta) {
        find(lineId).ifPresent(line -> {
            line.quantity += delta;
            if (line.quantity <= 0) {
                lines.remove(line);
            }
        });
    }

    /** Tira uma unidade da linha e a coloca numa linha própria, logo abaixo, para personalizar. */
    public void split(int lineId) {
        find(lineId).filter(line -> line.quantity > 1).ifPresent(line -> {
            line.quantity--;
            lines.add(lines.indexOf(line) + 1, new Line(++lastLineId, line.productId));
        });
    }

    public void remove(int lineId) {
        lines.removeIf(l -> l.id == lineId);
    }

    private Optional<Line> find(int lineId) {
        return lines.stream().filter(l -> l.id == lineId).findFirst();
    }

    public void clear() {
        lines.clear();
        category = "";
        customerName = "";
        customerPhone = "";
        customerAddress = "";
        type = OrderType.DELIVERY;
        paymentMethod = PaymentMethod.CASH;
        discount = "0";
        deliveryFee = "0";
        note = "";
        couponCode = "";
    }

    public String getCouponCode() {
        return couponCode;
    }

    public void setCouponCode(String couponCode) {
        this.couponCode = couponCode == null ? "" : couponCode.strip();
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category == null ? "" : category;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName == null ? "" : customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone == null ? "" : customerPhone;
    }

    public String getCustomerAddress() {
        return customerAddress;
    }

    public void setCustomerAddress(String customerAddress) {
        this.customerAddress = customerAddress == null ? "" : customerAddress;
    }

    public OrderType getType() {
        return type;
    }

    public void setType(OrderType type) {
        this.type = type;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getDiscount() {
        return discount;
    }

    public void setDiscount(String discount) {
        this.discount = discount == null ? "" : discount;
    }

    public String getDeliveryFee() {
        return deliveryFee;
    }

    public void setDeliveryFee(String deliveryFee) {
        this.deliveryFee = deliveryFee == null ? "" : deliveryFee;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note == null ? "" : note;
    }
}
