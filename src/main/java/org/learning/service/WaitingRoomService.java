package org.learning.service;

import io.lettuce.core.api.sync.RedisCommands;
import org.learning.model.WaitingRoomResult;
import org.learning.util.RedisUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

public class WaitingRoomService {

    private static final Logger log = LoggerFactory.getLogger(WaitingRoomService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalTime TATKAL_WINDOW_START = LocalTime.of(18, 40);
    private static final LocalTime TATKAL_WINDOW_END = LocalTime.of(19, 40);
    private static final int RELEASE_RATE_PER_SECOND = 10;

    public boolean isTatkalWindowActive() {
        LocalTime now = ZonedDateTime.now(IST).toLocalTime();
        return !now.isBefore(TATKAL_WINDOW_START) && now.isBefore(TATKAL_WINDOW_END);
    }

    public WaitingRoomResult joinQueue(UUID userId, UUID trainId, String journeyDate, String coachType) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        String queueKey = buildQueueKey(trainId, journeyDate, coachType);
        String member = userId.toString();
        String waitroomId = trainId + ":" + journeyDate + ":" + coachType + ":" + userId;

        Long existingPosition = redis.zrank(queueKey, member);
        if (existingPosition != null) {
            return new WaitingRoomResult(waitroomId, WaitingRoomResult.Status.QUEUED, existingPosition, "Already in queue");
        }

        double score = Instant.now().toEpochMilli();
        redis.zadd(queueKey, score, member);

        Long position = redis.zrank(queueKey, member);
        log.info("User {} joined waitroom for train={}, date={}, coachType={}, position={}",
                userId, trainId, journeyDate, coachType, position);

        return new WaitingRoomResult(waitroomId, WaitingRoomResult.Status.QUEUED, position, "You are in queue");
    }

    public WaitingRoomResult checkStatus(String waitroomId) {
        String[] parts = waitroomId.split(":");
        UUID trainId = UUID.fromString(parts[0]);
        String journeyDate = parts[1];
        String coachType = parts[2];
        String member = parts[3];

        RedisCommands<String, String> redis = RedisUtil.getCommands();
        String queueKey = buildQueueKey(trainId, journeyDate, coachType);

        Long position = redis.zrank(queueKey, member);
        if (position == null) {
            return new WaitingRoomResult(waitroomId, WaitingRoomResult.Status.READY, null, "Already processed or not in queue");
        }

        long releasedCount = getReleasedCount(trainId, journeyDate, coachType);

        if (position < releasedCount) {
            log.info("User is ready to proceed..");
            return new WaitingRoomResult(waitroomId, WaitingRoomResult.Status.READY, 0L, "Your turn! Proceed to confirm.");
        }

        long ahead = position - releasedCount;
        return new WaitingRoomResult(waitroomId, WaitingRoomResult.Status.QUEUED, ahead, "Waiting in queue");
    }

    public boolean confirmAndRemove(UUID userId, UUID trainId, String journeyDate, String coachType) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        String queueKey = buildQueueKey(trainId, journeyDate, coachType);
        String member = userId.toString();

        Long position = redis.zrank(queueKey, member);
        if (position == null) {
            return false;
        }

        long releasedCount = getReleasedCount(trainId, journeyDate, coachType);
        if (position >= releasedCount) {
            return false;
        }

        Long removed = redis.zrem(queueKey, member);
        return removed != null && removed > 0;
    }

    private long getReleasedCount(UUID trainId, String journeyDate, String coachType) {
        RedisCommands<String, String> redis = RedisUtil.getCommands();
        String openTimeKey = "tatkal_open:" + trainId + ":" + journeyDate + ":" + coachType;
        String openTimeStr = redis.get(openTimeKey);

        long tatkalOpenEpoch;
        if (openTimeStr != null) {
            tatkalOpenEpoch = Long.parseLong(openTimeStr);
        } else {
            ZonedDateTime todayOpen = ZonedDateTime.now(IST).with(LocalTime.of(10, 0));
            tatkalOpenEpoch = todayOpen.toInstant().toEpochMilli();
            redis.set(openTimeKey, String.valueOf(tatkalOpenEpoch));
            redis.expire(openTimeKey, 7200);
        }

        long now = Instant.now().toEpochMilli();
        long elapsedMs = now - tatkalOpenEpoch;
        if (elapsedMs <= 0) return 0;

        return (elapsedMs / 1000) * RELEASE_RATE_PER_SECOND;
    }

    private String buildQueueKey(UUID trainId, String journeyDate, String coachType) {
        return "waitroom:" + trainId + ":" + journeyDate + ":" + coachType;
    }
}
