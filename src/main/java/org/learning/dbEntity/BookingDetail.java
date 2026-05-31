package org.learning.dbEntity;

import java.util.UUID;

public class BookingDetail {
    private UUID bookingDetailId;
    private UUID bookingId;
    private UUID passengerId;
    private UUID seatId;
    private String status;
    private Integer waitlistNumber;

    public BookingDetail() {
    }

    public BookingDetail(UUID bookingDetailId, UUID bookingId, UUID passengerId, UUID seatId,
                         String status, Integer waitlistNumber) {
        this.bookingDetailId = bookingDetailId;
        this.bookingId = bookingId;
        this.passengerId = passengerId;
        this.seatId = seatId;
        this.status = status;
        this.waitlistNumber = waitlistNumber;
    }

    public UUID getBookingDetailId() {
        return bookingDetailId;
    }

    public void setBookingDetailId(UUID bookingDetailId) {
        this.bookingDetailId = bookingDetailId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public UUID getPassengerId() {
        return passengerId;
    }

    public void setPassengerId(UUID passengerId) {
        this.passengerId = passengerId;
    }

    public UUID getSeatId() {
        return seatId;
    }

    public void setSeatId(UUID seatId) {
        this.seatId = seatId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getWaitlistNumber() {
        return waitlistNumber;
    }

    public void setWaitlistNumber(Integer waitlistNumber) {
        this.waitlistNumber = waitlistNumber;
    }
}
