package org.learning.model;

import java.math.BigDecimal;
import java.util.UUID;

public class PaymentRequest {
    private UUID userId;
    private UUID holdId;
    private BigDecimal amount;
    private Mode paymentMode;
    private String paymentGateway;

    public enum Mode {
        UPI,
        CARD,
        NET_BANKING,
        WALLET
    }

    public PaymentRequest() {
    }

    public PaymentRequest(UUID userId, UUID holdId, BigDecimal amount, Mode paymentMode, String paymentGateway) {
        this.userId = userId;
        this.holdId = holdId;
        this.amount = amount;
        this.paymentMode = paymentMode;
        this.paymentGateway = paymentGateway;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getHoldId() {
        return holdId;
    }

    public void setHoldId(UUID holdId) {
        this.holdId = holdId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public Mode getPaymentMode() {
        return paymentMode;
    }

    public void setPaymentMode(Mode paymentMode) {
        this.paymentMode = paymentMode;
    }

    public String getPaymentGateway() {
        return paymentGateway;
    }

    public void setPaymentGateway(String paymentGateway) {
        this.paymentGateway = paymentGateway;
    }
}
