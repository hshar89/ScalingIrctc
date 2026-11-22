package org.learning.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class BookingSummary {
    private UUID bookingId;
    private String trainName;
    private int trainNumberUp;
    private String fromStation;
    private String toStation;
    private LocalDate journeyDate;
    private String coachType;
    private String bookingType;
    private BigDecimal bookingAmount;
    private List<PassengerDetail> passengers;

    public static class PassengerDetail {
        private UUID bookingPassengerId;
        private String firstName;
        private String lastName;
        private String status;
        private Integer seatNumber;
        private Integer waitlistNumber;

        public PassengerDetail() {
        }

        public PassengerDetail(UUID bookingPassengerId, String firstName, String lastName,
                               String status, Integer seatNumber, Integer waitlistNumber) {
            this.bookingPassengerId = bookingPassengerId;
            this.firstName = firstName;
            this.lastName = lastName;
            this.status = status;
            this.seatNumber = seatNumber;
            this.waitlistNumber = waitlistNumber;
        }

        public UUID getBookingPassengerId() {
            return bookingPassengerId;
        }

        public void setBookingPassengerId(UUID bookingPassengerId) {
            this.bookingPassengerId = bookingPassengerId;
        }

        public String getFirstName() {
            return firstName;
        }

        public void setFirstName(String firstName) {
            this.firstName = firstName;
        }

        public String getLastName() {
            return lastName;
        }

        public void setLastName(String lastName) {
            this.lastName = lastName;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Integer getSeatNumber() {
            return seatNumber;
        }

        public void setSeatNumber(Integer seatNumber) {
            this.seatNumber = seatNumber;
        }

        public Integer getWaitlistNumber() {
            return waitlistNumber;
        }

        public void setWaitlistNumber(Integer waitlistNumber) {
            this.waitlistNumber = waitlistNumber;
        }
    }

    public BookingSummary() {
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public String getTrainName() {
        return trainName;
    }

    public void setTrainName(String trainName) {
        this.trainName = trainName;
    }

    public int getTrainNumberUp() {
        return trainNumberUp;
    }

    public void setTrainNumberUp(int trainNumberUp) {
        this.trainNumberUp = trainNumberUp;
    }

    public String getFromStation() {
        return fromStation;
    }

    public void setFromStation(String fromStation) {
        this.fromStation = fromStation;
    }

    public String getToStation() {
        return toStation;
    }

    public void setToStation(String toStation) {
        this.toStation = toStation;
    }

    public LocalDate getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(LocalDate journeyDate) {
        this.journeyDate = journeyDate;
    }

    public String getCoachType() {
        return coachType;
    }

    public void setCoachType(String coachType) {
        this.coachType = coachType;
    }

    public String getBookingType() {
        return bookingType;
    }

    public void setBookingType(String bookingType) {
        this.bookingType = bookingType;
    }

    public BigDecimal getBookingAmount() {
        return bookingAmount;
    }

    public void setBookingAmount(BigDecimal bookingAmount) {
        this.bookingAmount = bookingAmount;
    }

    public List<PassengerDetail> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerDetail> passengers) {
        this.passengers = passengers;
    }
}
