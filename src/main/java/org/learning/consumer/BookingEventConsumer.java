package org.learning.consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.api.sync.RedisCommands;
import org.learning.service.AvailabilityCacheService;
import org.learning.util.DataSourceUtil;
import org.learning.util.RedisUtil;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class BookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventConsumer.class);
    private static final String TOPIC = "irctc.events.booking";
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private final AvailabilityCacheService availabilityCache = new AvailabilityCacheService();

    private final AtomicBoolean running = new AtomicBoolean(true);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private KafkaConsumer<String, String> consumer;

    @PostConstruct
    public void start() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "irctc-booking-event-processor");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");

        consumer = new KafkaConsumer<>(props);
        consumer.subscribe(List.of(TOPIC));

        executor.submit(this::pollLoop);
        log.info("BookingEventConsumer started, listening on topic: {}", TOPIC);
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        executor.shutdown();
        if (consumer != null) {
            consumer.wakeup();
        }
        log.info("BookingEventConsumer stopped");
    }

    private void pollLoop() {
        try {
            while (running.get()) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(1000));
                for (ConsumerRecord<String, String> record : records) {
                    try {
                        processEvent(record);
                    } catch (Exception e) {
                        log.error("Failed to process event at offset={}, key={}", record.offset(), record.key(), e);
                    }
                }
                if (!records.isEmpty()) {
                    consumer.commitSync();
                }
            }
        } catch (Exception e) {
            if (running.get()) {
                log.error("Consumer poll loop error", e);
            }
        } finally {
            consumer.close();
        }
    }

    private void processEvent(ConsumerRecord<String, String> record) throws Exception {
        JsonNode root = objectMapper.readTree(record.value());

        // Debezium wraps the actual data in a "payload" field (with schema envelope)
        JsonNode payload = root.has("payload") ? root.get("payload") : root;

        // Debezium Outbox Event Router puts event_type in Kafka headers
        String eventType = null;
        for (org.apache.kafka.common.header.Header header : record.headers()) {
            if ("event_type".equals(header.key())) {
                eventType = new String(header.value());
                break;
            }
        }

        // Fallback: check message body
        if (eventType == null && payload.has("event_type")) {
            eventType = payload.get("event_type").asText();
        }

        if (eventType == null) {
            log.warn("Could not determine event type from record at offset={}. Headers: {}, Body keys: {}",
                    record.offset(), record.headers(), payload.fieldNames());
            return;
        }

        log.info("Processing event: type={}, key={}", eventType, record.key());

        switch (eventType) {
            case "BOOKING_CONFIRMED" -> handleBookingConfirmed(payload);
            case "BOOKING_CANCELLED" -> handleBookingCancelled(payload);
            case "CACHE_WARM" -> handleCacheWarm(payload);
            default -> log.warn("Unknown event type: {}", eventType);
        }
    }

    private void handleBookingConfirmed(JsonNode payload) {
        String bookingId = payload.get("bookingId").asText();
        String userId = payload.get("userId").asText();
        String trainId = payload.get("trainId").asText();
        String journeyDate = payload.get("journeyDate").asText();
        String coachType = payload.get("coachType").asText();
        int confirmedCount = payload.has("confirmedCount") ? payload.get("confirmedCount").asInt() : 0;
        int waitlistCount = payload.has("waitlistCount") ? payload.get("waitlistCount").asInt() : 0;

        log.info("Booking confirmed: bookingId={}, confirmed={}, waitlisted={}", bookingId, confirmedCount, waitlistCount);

        // Update Redis leg counters from payload data (no DB query needed)
        int fromOrder = payload.get("boardingStationOrder").asInt();
        int toOrder = payload.get("arrivalStationOrder").asInt();
        UUID trainUUID = UUID.fromString(trainId);

        if (confirmedCount > 0) {
            availabilityCache.incrementLegs(trainUUID, journeyDate, coachType,
                    fromOrder, toOrder, "confirmed", confirmedCount);
        }
        if (waitlistCount > 0) {
            availabilityCache.incrementLegs(trainUUID, journeyDate, coachType,
                    fromOrder, toOrder, "waitlisted", waitlistCount);
        }

        // TODO: Send SMS/notification to user
    }

    private void handleBookingCancelled(JsonNode payload) {
        String bookingId = payload.get("bookingId").asText();
        String userId = payload.get("userId").asText();
        String trainId = payload.get("trainId").asText();
        String journeyDate = payload.get("journeyDate").asText();
        String coachType = payload.get("coachType").asText();
        JsonNode cancelledIds = payload.get("cancelledDetailIds");

        log.info("Booking cancelled: bookingId={}, cancelledDetails={}", bookingId, cancelledIds.size());

        // Update Redis leg counters from payload data (no DB query needed)
        int fromOrder = payload.get("boardingStationOrder").asInt();
        int toOrder = payload.get("arrivalStationOrder").asInt();
        UUID trainUUID = UUID.fromString(trainId);

        availabilityCache.decrementLegs(trainUUID, journeyDate, coachType,
                fromOrder, toOrder, "confirmed", cancelledIds.size());

        // Promote waitlisted passengers for the freed seats
        promoteWaitlist(bookingId, cancelledIds);

        // TODO: Send cancellation SMS/notification
    }

    private void handleCacheWarm(JsonNode payload) {
        String trainId = payload.get("trainId").asText();
        String journeyDate = payload.get("journeyDate").asText();
        JsonNode coachTypesNode = payload.get("coachTypes");

        log.info("Cache warm event: trainId={}, date={}, coachTypes={}", trainId, journeyDate, coachTypesNode);

        UUID trainUUID = UUID.fromString(trainId);
        RedisCommands<String, String> redis = RedisUtil.getCommands();

        try (Connection conn = DataSourceUtil.getConnection()) {
            // Get total legs for this train (number of stations - 1)
            int totalLegs = 0;
            String legCountSql = "SELECT MAX(station_order) - 1 AS total_legs FROM station_train WHERE train_id = ?::uuid";
            try (PreparedStatement ps = conn.prepareStatement(legCountSql)) {
                ps.setString(1, trainId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) totalLegs = rs.getInt("total_legs");
                }
            }

            for (int i = 0; i < coachTypesNode.size(); i++) {
                String coachType = coachTypesNode.get(i).asText();

                // Dedup: skip if already warmed (flag expires in 1 day)
                String warmFlag = "warmed:" + trainId + ":" + journeyDate + ":" + coachType;
                String set = redis.set(warmFlag, "1", io.lettuce.core.SetArgs.Builder.nx().ex(86400));
                if (set == null) {
                    log.debug("Cache already warmed for trainId={}, date={}, coachType={}, skipping",
                            trainId, journeyDate, coachType);
                    continue;
                }

                // Get total seats
                String totalSeatsSql = "SELECT SUM(seats) AS total FROM coach WHERE train_id = ?::uuid AND coach_type = ?";
                int totalSeats = 0;
                try (PreparedStatement ps = conn.prepareStatement(totalSeatsSql)) {
                    ps.setString(1, trainId);
                    ps.setString(2, coachType);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) totalSeats = rs.getInt("total");
                    }
                }

                availabilityCache.setTotalSeats(trainUUID, journeyDate, coachType, totalSeats, totalLegs);

                // Get confirmed + waitlisted counts per leg in one query
                String countsPerLegSql = """
                        SELECT leg, status, COUNT(*) AS count
                        FROM (
                            SELECT generate_series(b.boarding_station_order, b.arrival_station_order - 1) AS leg,
                                   bd.status
                            FROM booking_detail bd
                            JOIN booking b ON b.booking_id = bd.booking_id
                            WHERE b.train_id = ?::uuid
                              AND b.journey_date = ?
                              AND b.coach_type = ?
                              AND bd.status IN ('CONFIRMED', 'WAITLIST')
                        ) legs
                        GROUP BY leg, status
                        """;
                try (PreparedStatement ps = conn.prepareStatement(countsPerLegSql)) {
                    ps.setString(1, trainId);
                    ps.setDate(2, java.sql.Date.valueOf(LocalDate.parse(journeyDate)));
                    ps.setString(3, coachType);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            int leg = rs.getInt("leg");
                            String status = rs.getString("status");
                            int count = rs.getInt("count");
                            String legKey = "leg:" + trainId + ":" + journeyDate + ":" + coachType + ":" + leg;
                            if ("CONFIRMED".equals(status)) {
                                redis.hset(legKey, "confirmed", String.valueOf(count));
                            } else {
                                redis.hset(legKey, "waitlisted", String.valueOf(count));
                            }
                        }
                    }
                }

                log.info("Cache warmed for trainId={}, date={}, coachType={}, totalSeats={}",
                        trainId, journeyDate, coachType, totalSeats);
            }
        } catch (SQLException e) {
            log.error("Failed to warm cache for trainId={}, date={}", trainId, journeyDate, e);
        }
    }

    private void promoteWaitlist(String bookingId, JsonNode cancelledDetailIds) {
        String findFreedSeatsSql = """
                SELECT bd.seat_id, b.train_id, b.journey_date, b.coach_type,
                       b.boarding_station_order, b.arrival_station_order
                FROM booking_detail bd
                JOIN booking b ON b.booking_id = bd.booking_id
                WHERE bd.booking_detail_id = ?::uuid
                  AND bd.status = 'CANCELLED'
                  AND bd.seat_id IS NOT NULL
                """;

        String findAllWaitlistedSql = """
                SELECT bd.booking_detail_id, bd.waitlist_number,
                       b.boarding_station_order AS wl_boarding_order,
                       b.arrival_station_order AS wl_arrival_order
                FROM booking_detail bd
                JOIN booking b ON b.booking_id = bd.booking_id
                WHERE bd.status = 'WAITLIST'
                  AND b.train_id = ?::uuid
                  AND b.journey_date = ?
                  AND b.coach_type = ?
                  AND b.boarding_station_order < ?
                  AND b.arrival_station_order > ?
                ORDER BY bd.waitlist_number ASC
                """;

        String checkSeatFreeSql = """
                SELECT COUNT(*) AS overlap_count
                FROM booking_detail bd
                JOIN booking b ON b.booking_id = bd.booking_id
                WHERE bd.seat_id = ?::uuid
                  AND bd.status = 'CONFIRMED'
                  AND b.train_id = ?::uuid
                  AND b.journey_date = ?
                  AND b.boarding_station_order < ?
                  AND b.arrival_station_order > ?
                """;

        String promoteSql = """
                UPDATE booking_detail
                SET status = 'CONFIRMED', seat_id = ?::uuid, waitlist_number = NULL
                WHERE booking_detail_id = ?::uuid AND status = 'WAITLIST'
                """;

        String renumberSql = """
                UPDATE booking_detail bd
                SET waitlist_number = waitlist_number - 1
                FROM booking b
                WHERE bd.booking_id = b.booking_id
                  AND bd.status = 'WAITLIST'
                  AND b.train_id = ?::uuid
                  AND b.journey_date = ?
                  AND b.coach_type = ?
                  AND b.boarding_station_order < ?
                  AND b.arrival_station_order > ?
                  AND bd.waitlist_number > ?
                """;

        try (Connection conn = DataSourceUtil.getConnection()) {
            conn.setAutoCommit(false);

            for (int i = 0; i < cancelledDetailIds.size(); i++) {
                String detailId = cancelledDetailIds.get(i).asText();
                UUID seatId = null;
                UUID trainId = null;
                java.sql.Date journeyDate = null;
                String coachType = null;
                short boardingOrder = 0;
                short arrivalOrder = 0;

                // Find the freed seat details
                try (PreparedStatement ps = conn.prepareStatement(findFreedSeatsSql)) {
                    ps.setString(1, detailId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) continue;
                        seatId = rs.getObject("seat_id", UUID.class);
                        if (seatId == null) continue;
                        trainId = rs.getObject("train_id", UUID.class);
                        journeyDate = rs.getDate("journey_date");
                        coachType = rs.getString("coach_type");
                        boardingOrder = rs.getShort("boarding_station_order");
                        arrivalOrder = rs.getShort("arrival_station_order");
                    }
                }

                // Find all waitlisted passengers in order
                List<UUID> wlDetailIds = new ArrayList<>();
                List<Integer> wlNumbers = new ArrayList<>();
                List<Short> wlBoardingOrders = new ArrayList<>();
                List<Short> wlArrivalOrders = new ArrayList<>();

                try (PreparedStatement ps = conn.prepareStatement(findAllWaitlistedSql)) {
                    ps.setString(1, trainId.toString());
                    ps.setDate(2, journeyDate);
                    ps.setString(3, coachType);
                    ps.setShort(4, arrivalOrder);
                    ps.setShort(5, boardingOrder);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            wlDetailIds.add(rs.getObject("booking_detail_id", UUID.class));
                            wlNumbers.add(rs.getInt("waitlist_number"));
                            wlBoardingOrders.add(rs.getShort("wl_boarding_order"));
                            wlArrivalOrders.add(rs.getShort("wl_arrival_order"));
                        }
                    }
                }

                if (wlDetailIds.isEmpty()) continue;

                // Try each waitlisted passenger in order until one fits the freed seat
                boolean promoted = false;
                for (int w = 0; w < wlDetailIds.size(); w++) {
                    short wlBoardingOrder = wlBoardingOrders.get(w);
                    short wlArrivalOrder = wlArrivalOrders.get(w);

                    // Check if seat is free for this passenger's segment
                    boolean seatFree = false;
                    try (PreparedStatement ps = conn.prepareStatement(checkSeatFreeSql)) {
                        ps.setString(1, seatId.toString());
                        ps.setString(2, trainId.toString());
                        ps.setDate(3, journeyDate);
                        ps.setShort(4, wlArrivalOrder);
                        ps.setShort(5, wlBoardingOrder);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                seatFree = rs.getInt("overlap_count") == 0;
                            }
                        }
                    }

                    if (!seatFree) continue;

                    // Promote this passenger
                    UUID promotedDetailId = wlDetailIds.get(w);
                    int promotedWlNumber = wlNumbers.get(w);

                    try (PreparedStatement ps = conn.prepareStatement(promoteSql)) {
                        ps.setString(1, seatId.toString());
                        ps.setString(2, promotedDetailId.toString());
                        ps.executeUpdate();
                    }

                    // Renumber: decrement waitlist_number for passengers in the same segment lane
                    try (PreparedStatement ps = conn.prepareStatement(renumberSql)) {
                        ps.setString(1, trainId.toString());
                        ps.setDate(2, journeyDate);
                        ps.setString(3, coachType);
                        ps.setShort(4, wlArrivalOrder);
                        ps.setShort(5, wlBoardingOrder);
                        ps.setInt(6, promotedWlNumber);
                        ps.executeUpdate();
                    }

                    log.info("Promoted bookingDetailId={} to seat={}, renumbered remaining waitlist",
                            promotedDetailId, seatId);
                    promoted = true;
                    break;
                }

                if (!promoted) {
                    log.info("No waitlisted passenger could be promoted to seat {} (all segments overlap)", seatId);
                }
            }

            conn.commit();
        } catch (SQLException e) {
            log.error("Failed to promote waitlist for bookingId={}", bookingId, e);
        }
    }
}
