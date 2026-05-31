package org.learning.model;

public class PaymentResult {
    private String transactionId;
    private String paymentGateway;
    private Status status;
    private String message;

    public enum Status {
        SUCCESS,
        FAILED,
        PENDING
    }

    public PaymentResult() {
    }

    public PaymentResult(String transactionId, String paymentGateway, Status status, String message) {
        this.transactionId = transactionId;
        this.paymentGateway = paymentGateway;
        this.status = status;
        this.message = message;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public String getPaymentGateway() {
        return paymentGateway;
    }

    public void setPaymentGateway(String paymentGateway) {
        this.paymentGateway = paymentGateway;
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
