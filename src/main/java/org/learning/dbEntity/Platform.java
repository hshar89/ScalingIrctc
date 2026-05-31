package org.learning.dbEntity;

import java.util.UUID;

public class Platform {
    private UUID id;
    private Short platformNumber;
    private UUID stationId;

    public Platform() {
    }

    public Platform(UUID id, Short platformNumber, UUID stationId) {
        this.id = id;
        this.platformNumber = platformNumber;
        this.stationId = stationId;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Short getPlatformNumber() {
        return platformNumber;
    }

    public void setPlatformNumber(Short platformNumber) {
        this.platformNumber = platformNumber;
    }

    public UUID getStationId() {
        return stationId;
    }

    public void setStationId(UUID stationId) {
        this.stationId = stationId;
    }
}
