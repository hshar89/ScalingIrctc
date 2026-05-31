package org.learning.dbEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public class Booking {
    private UUID bookingId;
    private UUID bookedBy;
    private LocalDate bookingDate;
    private BigDecimal bookingAmount;
    private UUID boardingStation;
    private UUID arrivalStation;
    private OffsetDateTime journeyDate;
    private UUID trainId;
    private String coachType;
    private String bookingType;

    public Booking() {
    }

    public Booking(UUID bookingId, UUID bookedBy, LocalDate bookingDate, BigDecimal bookingAmount,
                   UUID boardingStation, UUID arrivalStation, OffsetDateTime journeyDate, UUID trainId,
                   String coachType, String bookingType) {
        this.bookingId = bookingId;
        this.bookedBy = bookedBy;
        this.bookingDate = bookingDate;
        this.bookingAmount = bookingAmount;
        this.boardingStation = boardingStation;
        this.arrivalStation = arrivalStation;
        this.journeyDate = journeyDate;
        this.trainId = trainId;
        this.coachType = coachType;
        this.bookingType = bookingType;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public void setBookingId(UUID bookingId) {
        this.bookingId = bookingId;
    }

    public UUID getBookedBy() {
        return bookedBy;
    }

    public void setBookedBy(UUID bookedBy) {
        this.bookedBy = bookedBy;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }

    public void setBookingDate(LocalDate bookingDate) {
        this.bookingDate = bookingDate;
    }

    public BigDecimal getBookingAmount() {
        return bookingAmount;
    }

    public void setBookingAmount(BigDecimal bookingAmount) {
        this.bookingAmount = bookingAmount;
    }

    public UUID getBoardingStation() {
        return boardingStation;
    }

    public void setBoardingStation(UUID boardingStation) {
        this.boardingStation = boardingStation;
    }

    public UUID getArrivalStation() {
        return arrivalStation;
    }

    public void setArrivalStation(UUID arrivalStation) {
        this.arrivalStation = arrivalStation;
    }

    public OffsetDateTime getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(OffsetDateTime journeyDate) {
        this.journeyDate = journeyDate;
    }

    public UUID getTrainId() {
        return trainId;
    }

    public void setTrainId(UUID trainId) {
        this.trainId = trainId;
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
}
