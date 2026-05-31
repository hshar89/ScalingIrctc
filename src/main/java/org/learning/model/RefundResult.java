package org.learning.model;

import java.math.BigDecimal;

public class RefundResult {
    private String refundTransactionId;
    private String originalTransactionId;
    private BigDecimal refundedAmount;
    private Status status;
    private String message;

    public enum Status {
        SUCCESS,
        FAILED,
        PENDING
    }

    public RefundResult() {
    }

    public RefundResult(String refundTransactionId, String originalTransactionId,
                        BigDecimal refundedAmount, Status status, String message) {
        this.refundTransactionId = refundTransactionId;
        this.originalTransactionId = originalTransactionId;
        this.refundedAmount = refundedAmount;
        this.status = status;
        this.message = message;
    }

    public String getRefundTransactionId() {
        return refundTransactionId;
    }

    public void setRefundTransactionId(String refundTransactionId) {
        this.refundTransactionId = refundTransactionId;
    }

    public String getOriginalTransactionId() {
        return originalTransactionId;
    }

    public void setOriginalTransactionId(String originalTransactionId) {
        this.originalTransactionId = originalTransactionId;
    }

    public BigDecimal getRefundedAmount() {
        return refundedAmount;
    }

    public void setRefundedAmount(BigDecimal refundedAmount) {
        this.refundedAmount = refundedAmount;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
