package org.learning.dbEntity;

import java.time.LocalDate;
import java.util.UUID;

public class Train {
    private UUID id;
    private String name;
    private Integer trainNumberUp;
    private Integer trainNumberDown;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;

    public Train() {
    }

    public Train(UUID id, String name, Integer trainNumberUp, Integer trainNumberDown,
                 LocalDate effectiveFrom, LocalDate effectiveTo) {
        this.id = id;
        this.name = name;
        this.trainNumberUp = trainNumberUp;
        this.trainNumberDown = trainNumberDown;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getTrainNumberUp() {
        return trainNumberUp;
    }

    public void setTrainNumberUp(Integer trainNumberUp) {
        this.trainNumberUp = trainNumberUp;
    }

    public Integer getTrainNumberDown() {
        return trainNumberDown;
    }

    public void setTrainNumberDown(Integer trainNumberDown) {
        this.trainNumberDown = trainNumberDown;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public void setEffectiveFrom(LocalDate effectiveFrom) {
        this.effectiveFrom = effectiveFrom;
    }

    public LocalDate getEffectiveTo() {
        return effectiveTo;
    }

    public void setEffectiveTo(LocalDate effectiveTo) {
        this.effectiveTo = effectiveTo;
    }
}
