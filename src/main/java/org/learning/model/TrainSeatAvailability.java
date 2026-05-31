package org.learning.model;

import java.util.UUID;

public class TrainSeatAvailability {
    private UUID trainId;
    private PerCategoryAvailability perCategoryAvailability;

    public TrainSeatAvailability(){}

    public static class PerCategoryAvailability{
        private String category;
        private int availableCapacity;
        private int waitlistCount;

        public PerCategoryAvailability(){}

        public PerCategoryAvailability(String category, int availableCapacity, int waitlistCount) {
            this.category = category;
            this.availableCapacity = availableCapacity;
            this.waitlistCount = waitlistCount;
        }

        public String getCategory() {
            return category;
        }

        public void setCategory(String category) {
            this.category = category;
        }

        public int getAvailableCapacity() {
            return availableCapacity;
        }

        public void setAvailableCapacity(int availableCapacity) {
            this.availableCapacity = availableCapacity;
        }

        public int getWaitlistCount() {
            return waitlistCount;
        }

        public void setWaitlistCount(int waitlistCount) {
            this.waitlistCount = waitlistCount;
        }
    }

    public TrainSeatAvailability(UUID trainId, PerCategoryAvailability perCategoryAvailability) {
        this.trainId = trainId;
        this.perCategoryAvailability = perCategoryAvailability;
    }

    public UUID getTrainId() {
        return trainId;
    }

    public void setTrainId(UUID trainId) {
        this.trainId = trainId;
    }

    public PerCategoryAvailability getPerCategoryAvailability() {
        return perCategoryAvailability;
    }

    public void setPerCategoryAvailability(PerCategoryAvailability perCategoryAvailability) {
        this.perCategoryAvailability = perCategoryAvailability;
    }
}
