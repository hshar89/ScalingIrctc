package org.learning.model;


public class PassengerSeatSelection {
    private Passenger passenger;
    private PreferredSeatType preferredSeatType;
    private String coachType;

    public PassengerSeatSelection() {
    }

    public PassengerSeatSelection(Passenger passenger, PreferredSeatType preferredSeatType, String coachType) {
        this.passenger = passenger;
        this.preferredSeatType = preferredSeatType;
        this.coachType = coachType;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public PreferredSeatType getPreferredSeatType() {
        return preferredSeatType;
    }

    public String getCoachType() {
        return coachType;
    }

    public enum PreferredSeatType{
        UPPER,
        LOWER,
        SIDE_UPPER,
        SIDE_LOWER;
    }
}
