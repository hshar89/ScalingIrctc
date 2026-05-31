package org.learning.model;

import java.util.List;
import java.util.UUID;

public class SeatHoldRequest {
    private UUID userId;
    private UUID trainId;
    private String fromStation;
    private String toStation;
    private String journeyDate;
    private String bookingCategory;
    private List<PassengerInfo> passengers;

    public static class PassengerInfo {
        private String firstName;
        private String lastName;
        private int age;
        private String gender;
        private String coachType;
        private String preferredSeatType;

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

        public int getAge() {
            return age;
        }

        public void setAge(int age) {
            this.age = age;
        }

        public String getGender() {
            return gender;
        }

        public void setGender(String gender) {
            this.gender = gender;
        }

        public String getCoachType() {
            return coachType;
        }

        public void setCoachType(String coachType) {
            this.coachType = coachType;
        }

        public String getPreferredSeatType() {
            return preferredSeatType;
        }

        public void setPreferredSeatType(String preferredSeatType) {
            this.preferredSeatType = preferredSeatType;
        }
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getTrainId() {
        return trainId;
    }

    public void setTrainId(UUID trainId) {
        this.trainId = trainId;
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

    public String getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(String journeyDate) {
        this.journeyDate = journeyDate;
    }

    public String getBookingCategory() {
        return bookingCategory;
    }

    public void setBookingCategory(String bookingCategory) {
        this.bookingCategory = bookingCategory;
    }

    public List<PassengerInfo> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerInfo> passengers) {
        this.passengers = passengers;
    }
}
