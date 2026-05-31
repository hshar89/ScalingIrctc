package org.learning.model;

public class PaymentStatus {
    private String transactionId;
    private PaymentResult.Status status;
    private String message;

    public PaymentStatus() {
    }

    public PaymentStatus(String transactionId, PaymentResult.Status status, String message) {
        this.transactionId = transactionId;
        this.status = status;
        this.message = message;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public PaymentResult.Status getStatus() {
        return status;
    }

    public void setStatus(PaymentResult.Status status) {
        this.status = status;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
