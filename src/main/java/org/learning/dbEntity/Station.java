package org.learning.dbEntity;

import java.util.UUID;

public class Station {
    private UUID stationId;
    private String name;
    private String stationCode;

    public Station() {
    }

    public Station(UUID stationId, String name, String stationCode) {
        this.stationId = stationId;
        this.name = name;
        this.stationCode = stationCode;
    }

    public UUID getStationId() {
        return stationId;
    }

    public void setStationId(UUID stationId) {
        this.stationId = stationId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getStationCode() {
        return stationCode;
    }

    public void setStationCode(String stationCode) {
        this.stationCode = stationCode;
    }
}
