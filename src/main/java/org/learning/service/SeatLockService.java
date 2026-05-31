package org.learning.service;

import io.lettuce.core.SetArgs;
import io.lettuce.core.api.sync.RedisCommands;
import org.learning.util.RedisUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SeatLockService {

    private static final Logger log = LoggerFactory.getLogger(SeatLockService.class);
    private static final long LOCK_TTL_SECONDS = 60;

    public List<UUID> tryLockSeats(List<UUID> candidateSeatIds, UUID trainId, String journeyDate,
                                   UUID userId, UUID holdGroupId, int required) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        List<UUID> lockedSeats = new ArrayList<>();
        String lockValue = userId.toString() + ":" + holdGroupId.toString();

        for (UUID seatId : candidateSeatIds) {
            if (lockedSeats.size() >= required) {
                break;
            }
            String key = buildKey(seatId, trainId, journeyDate);
            String result = redis.set(key, lockValue, SetArgs.Builder.nx().ex(LOCK_TTL_SECONDS));
            if ("OK".equals(result)) {
                lockedSeats.add(seatId);
            }
        }

        if (lockedSeats.size() < required) {
            log.warn("Could only lock {}/{} seats for trainId={}, date={}", lockedSeats.size(), required, trainId, journeyDate);
            releaseSeats(lockedSeats, trainId, journeyDate);
            return List.of();
        }

        return lockedSeats;
    }

    public void releaseSeats(List<UUID> seatIds, UUID trainId, String journeyDate) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        for (UUID seatId : seatIds) {
            String key = buildKey(seatId, trainId, journeyDate);
            redis.del(key);
        }
    }

    private String buildKey(UUID seatId, UUID trainId, String journeyDate) {
        return "seat_lock:" + seatId + ":" + trainId + ":" + journeyDate;
    }
}
