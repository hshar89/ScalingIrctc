package org.learning.dbEntity;

import java.util.UUID;

public class Seat {
    private UUID id;
    private Short seatNumber;
    private UUID coachId;
    private String seatType;

    public Seat() {
    }

    public Seat(UUID id, Short seatNumber, UUID coachId, String seatType) {
        this.id = id;
        this.seatNumber = seatNumber;
        this.coachId = coachId;
        this.seatType = seatType;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Short getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(Short seatNumber) {
        this.seatNumber = seatNumber;
    }

    public UUID getCoachId() {
        return coachId;
    }

    public void setCoachId(UUID coachId) {
        this.coachId = coachId;
    }

    public String getSeatType() {
        return seatType;
    }

    public void setSeatType(String seatType) {
        this.seatType = seatType;
    }
}
