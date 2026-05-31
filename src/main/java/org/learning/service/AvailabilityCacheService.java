package org.learning.service;

import io.lettuce.core.api.sync.RedisCommands;
import org.learning.util.RedisUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Component
public class AvailabilityCacheService {

    private static final Logger log = LoggerFactory.getLogger(AvailabilityCacheService.class);

    public void incrementLegs(UUID trainId, String journeyDate, String coachType,
                              int fromOrder, int toOrder, String field, int count) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        long ttl = calculateTtl(journeyDate);

        for (int leg = fromOrder; leg < toOrder; leg++) {
            String key = buildLegKey(trainId, journeyDate, coachType, leg);
            redis.hincrby(key, field, count);
            redis.expire(key, ttl);
        }
    }

    public void decrementLegs(UUID trainId, String journeyDate, String coachType,
                              int fromOrder, int toOrder, String field, int count) {
        incrementLegs(trainId, journeyDate, coachType, fromOrder, toOrder, field, -count);
    }

    public void setTotalSeats(UUID trainId, String journeyDate, String coachType, int totalSeats, int totalLegs) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        long ttl = calculateTtl(journeyDate);

        for (int leg = 1; leg <= totalLegs; leg++) {
            String key = buildLegKey(trainId, journeyDate, coachType, leg);
            redis.hsetnx(key, "total", String.valueOf(totalSeats));
            redis.expire(key, ttl);
        }
    }

    public AvailabilitySnapshot getAvailability(UUID trainId, String journeyDate, String coachType,
                                                int fromOrder, int toOrder) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();

        int maxConfirmed = 0;
        int totalSeats = 0;
        int waitlisted = 0;
        boolean cacheHit = true;

        for (int leg = fromOrder; leg < toOrder; leg++) {
            String key = buildLegKey(trainId, journeyDate, coachType, leg);

            String totalStr = redis.hget(key, "total");
            if (totalStr == null) {
                cacheHit = false;
                break;
            }

            totalSeats = Integer.parseInt(totalStr);
            String confirmedStr = redis.hget(key, "confirmed");
            int confirmed = confirmedStr != null ? Integer.parseInt(confirmedStr) : 0;
            String waitlistStr = redis.hget(key, "waitlisted");
            int waitList = waitlistStr!=null ? Integer.parseInt(waitlistStr): 0;
            maxConfirmed = Math.max(maxConfirmed, confirmed);
            waitlisted = Math.max(waitlisted, waitList);
        }

        int available = cacheHit ? Math.max(0, totalSeats - maxConfirmed) : -1;
        return new AvailabilitySnapshot(available, waitlisted, totalSeats, cacheHit);
    }

    private long calculateTtl(String journeyDate) {
        LocalDate journey = LocalDate.parse(journeyDate);
        LocalDate today = LocalDate.now();
        long daysUntilJourney = ChronoUnit.DAYS.between(today, journey);
        return Math.max((daysUntilJourney + 1) * 86400, 86400);
    }

    private String buildLegKey(UUID trainId, String journeyDate, String coachType, int leg) {
        return "leg:" + trainId + ":" + journeyDate + ":" + coachType + ":" + leg;
    }

    private String buildWaitlistKey(UUID trainId, String journeyDate, String coachType) {
        return "waitlist:" + trainId + ":" + journeyDate + ":" + coachType;
    }

    public static class AvailabilitySnapshot {
        private final int available;
        private final int waitlisted;
        private final int totalSeats;
        private final boolean cacheHit;

        public AvailabilitySnapshot(int available, int waitlisted, int totalSeats, boolean cacheHit) {
            this.available = available;
            this.waitlisted = waitlisted;
            this.totalSeats = totalSeats;
            this.cacheHit = cacheHit;
        }

        public int getAvailable() {
            return available;
        }

        public int getWaitlisted() {
            return waitlisted;
        }

        public int getTotalSeats() {
            return totalSeats;
        }

        public boolean isCacheHit() {
            return cacheHit;
        }
    }
}
