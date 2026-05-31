package org.learning.model;

import java.util.ArrayList;
import java.util.List;

public class BookingResult {

    private List<SeatBookingStatus> seatBookingStatus;
    private String bookingId;
    private Status status;
    private String errMessage;

    public BookingResult(String bookingId, Status status){
        this(bookingId, status, null);
    }

    public BookingResult(String bookingId, Status status, String errMessage){
        this.bookingId = bookingId;
        this.seatBookingStatus = new ArrayList<>();
        this.status = status;
        this.errMessage = errMessage;
    }

    public void addSeatBooking(SeatBookingStatus seatBooking){
        this.seatBookingStatus.add(seatBooking);
    }

    public String getBookingId() {
        return bookingId;
    }

    public Status getStatus() {
        return status;
    }

    public String getErrMessage() {
        return errMessage;
    }

    public List<SeatBookingStatus> getSeatBookingStatus() {
        return seatBookingStatus;
    }

    public static class SeatBookingStatus {
        private Passenger passenger;
        private int seatNumber;
        private String coachId;

        public SeatBookingStatus(Passenger passenger, int seatNumber, String coachId) {
            this.passenger = passenger;
            this.seatNumber = seatNumber;
            this.coachId = coachId;
        }

        public Passenger getPassenger() {
            return passenger;
        }

        public int getSeatNumber() {
            return seatNumber;
        }

        public String getCoachId() {
            return coachId;
        }
    }

    public enum Status{
        ERROR,
        SUCCESS;
    }

    public enum BookingStatus{
        RESERVED,
        WAIT_LIST
    }
}
