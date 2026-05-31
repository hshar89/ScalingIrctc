package org.learning.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public class CancelBookingResult {
    private UUID bookingId;
    private Status status;
    private String message;
    private int cancelledCount;
    private BigDecimal refundAmount;

    public enum Status {
        SUCCESS,
        PARTIAL,
        FAILED
    }

    public CancelBookingResult() {
    }

    public CancelBookingResult(UUID bookingId, Status status, String message, int cancelledCount, BigDecimal refundAmount) {
        this.bookingId = bookingId;
        this.status = status;
        this.message = message;
        this.cancelledCount = cancelledCount;
        this.refundAmount = refundAmount;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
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

    public int getCancelledCount() {
        return cancelledCount;
    }

    public void setCancelledCount(int cancelledCount) {
        this.cancelledCount = cancelledCount;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(BigDecimal refundAmount) {
        this.refundAmount = refundAmount;
    }
}
