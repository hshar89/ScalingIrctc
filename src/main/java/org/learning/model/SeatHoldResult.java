package org.learning.model;

import java.util.UUID;

public class SeatHoldResult {
    private UUID seatHoldId;
    private Status seatHoldStatus;
    private String message;
    private boolean retryable;
    private boolean waitlisted;
    private Integer waitlistNumber;

    public SeatHoldResult() {
    }

    public SeatHoldResult(UUID seatHoldId, Status seatHoldStatus) {
        this(seatHoldId, seatHoldStatus, null, false, false, null);
    }

    public SeatHoldResult(UUID seatHoldId, Status seatHoldStatus, String message) {
        this(seatHoldId, seatHoldStatus, message, false, false, null);
    }

    public SeatHoldResult(UUID seatHoldId, Status seatHoldStatus, String message, boolean retryable) {
        this(seatHoldId, seatHoldStatus, message, retryable, false, null);
    }

    public SeatHoldResult(UUID seatHoldId, Status seatHoldStatus, String message, boolean retryable,
                          boolean waitlisted, Integer waitlistNumber) {
        this.seatHoldId = seatHoldId;
        this.seatHoldStatus = seatHoldStatus;
        this.message = message;
        this.retryable = retryable;
        this.waitlisted = waitlisted;
        this.waitlistNumber = waitlistNumber;
    }

    public UUID getSeatHoldId() {
        return seatHoldId;
    }

    public Status getSeatHoldStatus() {
        return seatHoldStatus;
    }

    public String getMessage() {
        return message;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public boolean isWaitlisted() {
        return waitlisted;
    }

    public Integer getWaitlistNumber() {
        return waitlistNumber;
    }

    public void setSeatHoldId(UUID seatHoldId) {
        this.seatHoldId = seatHoldId;
    }

    public void setSeatHoldStatus(Status seatHoldStatus) {
        this.seatHoldStatus = seatHoldStatus;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public void setRetryable(boolean retryable) {
        this.retryable = retryable;
    }

    public void setWaitlisted(boolean waitlisted) {
        this.waitlisted = waitlisted;
    }

    public void setWaitlistNumber(Integer waitlistNumber) {
        this.waitlistNumber = waitlistNumber;
    }

    public enum Status {
        SUCCESS,
        FAILED
    }
}
