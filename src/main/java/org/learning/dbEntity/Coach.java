package org.learning.dbEntity;

import java.util.UUID;

public class Coach {
    private UUID id;
    private String coachType;
    private Integer seats;
    private Boolean hasTatkal = false;
    private Integer tatkalQuota = 0;

    public Coach() {
    }

    public Coach(UUID id, String coachType, Integer seats) {
        this.id = id;
        this.coachType = coachType;
        this.seats = seats;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getCoachType() {
        return coachType;
    }

    public void setCoachType(String coachType) {
        this.coachType = coachType;
    }

    public Integer getSeats() {
        return seats;
    }

    public void setSeats(Integer seats) {
        this.seats = seats;
    }

    public Boolean getHasTatkal() {
        return hasTatkal;
    }

    public void setHasTatkal(Boolean hasTatkal) {
        this.hasTatkal = hasTatkal;
    }

    public Integer getTatkalQuota() {
        return tatkalQuota;
    }

    public void setTatkalQuota(Integer tatkalQuota) {
        this.tatkalQuota = tatkalQuota;
    }
}
