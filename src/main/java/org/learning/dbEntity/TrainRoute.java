package org.learning.dbEntity;

import java.time.LocalTime;
import java.util.UUID;

public class TrainRoute {
    private UUID id;
    private UUID stationId;
    private UUID trainId;
    private UUID platformId;
    private Short stationOrder;
    private LocalTime arrivalTime;
    private LocalTime departureTime;
    private Integer distanceKm;
    private Boolean runsMon = true;
    private Boolean runsTue = true;
    private Boolean runsWed = true;
    private Boolean runsThu = true;
    private Boolean runsFri = true;
    private Boolean runsSat = true;
    private Boolean runsSun = true;

    public TrainRoute() {
    }

    public TrainRoute(UUID id, UUID stationId, UUID trainId, UUID platformId, Short stationOrder,
                        Boolean runsMon, Boolean runsTue, Boolean runsWed,
                        Boolean runsThu, Boolean runsFri, Boolean runsSat, Boolean runsSun) {
        this.id = id;
        this.stationId = stationId;
        this.trainId = trainId;
        this.platformId = platformId;
        this.stationOrder = stationOrder;
        this.runsMon = runsMon;
        this.runsTue = runsTue;
        this.runsWed = runsWed;
        this.runsThu = runsThu;
        this.runsFri = runsFri;
        this.runsSat = runsSat;
        this.runsSun = runsSun;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getStationId() {
        return stationId;
    }

    public void setStationId(UUID stationId) {
        this.stationId = stationId;
    }

    public UUID getTrainId() {
        return trainId;
    }

    public void setTrainId(UUID trainId) {
        this.trainId = trainId;
    }

    public UUID getPlatformId() {
        return platformId;
    }

    public void setPlatformId(UUID platformId) {
        this.platformId = platformId;
    }

    public Short getStationOrder() {
        return stationOrder;
    }

    public void setStationOrder(Short stationOrder) {
        this.stationOrder = stationOrder;
    }

    public LocalTime getArrivalTime() {
        return arrivalTime;
    }

    public void setArrivalTime(LocalTime arrivalTime) {
        this.arrivalTime = arrivalTime;
    }

    public LocalTime getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(LocalTime departureTime) {
        this.departureTime = departureTime;
    }

    public Integer getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(Integer distanceKm) {
        this.distanceKm = distanceKm;
    }

    public Boolean getRunsMon() {
        return runsMon;
    }

    public void setRunsMon(Boolean runsMon) {
        this.runsMon = runsMon;
    }

    public Boolean getRunsTue() {
        return runsTue;
    }

    public void setRunsTue(Boolean runsTue) {
        this.runsTue = runsTue;
    }

    public Boolean getRunsWed() {
        return runsWed;
    }

    public void setRunsWed(Boolean runsWed) {
        this.runsWed = runsWed;
    }

    public Boolean getRunsThu() {
        return runsThu;
    }

    public void setRunsThu(Boolean runsThu) {
        this.runsThu = runsThu;
    }

    public Boolean getRunsFri() {
        return runsFri;
    }

    public void setRunsFri(Boolean runsFri) {
        this.runsFri = runsFri;
    }

    public Boolean getRunsSat() {
        return runsSat;
    }

    public void setRunsSat(Boolean runsSat) {
        this.runsSat = runsSat;
    }

    public Boolean getRunsSun() {
        return runsSun;
    }

    public void setRunsSun(Boolean runsSun) {
        this.runsSun = runsSun;
    }
}
