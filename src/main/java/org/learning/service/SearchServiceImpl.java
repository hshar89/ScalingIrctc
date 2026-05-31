package org.learning.service;

import org.learning.dbEntity.Station;
import org.learning.dbEntity.Train;
import org.learning.model.BookingCategory;
import org.learning.model.TrainSeatAvailability;
import org.learning.util.DataSourceUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
public class SearchServiceImpl implements SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchServiceImpl.class);
    private final AvailabilityCacheService availabilityCacheService;
    private final ElasticsearchSearchService esSearchService;

    public SearchServiceImpl(AvailabilityCacheService availabilityCacheService,
                             ElasticsearchSearchService esSearchService) {
        this.availabilityCacheService = availabilityCacheService;
        this.esSearchService = esSearchService;
    }

    private static final String[] DAY_COLUMNS = {
            "runs_mon", "runs_tue", "runs_wed", "runs_thu", "runs_fri", "runs_sat", "runs_sun"
    };

    @Override
    public List<Train> getTrainBetweenStations(UUID fromStation, UUID toStation, Date journeyDate,
                                               BookingCategory bookingCategory) {
        LocalDate jDate = new java.sql.Date(journeyDate.getTime()).toLocalDate();

        try {
            List<Train> trains = esSearchService.searchTrains(fromStation, toStation, jDate);
            // Filter by effective dates
            trains = trains.stream()
                    .filter(t -> (t.getEffectiveFrom() == null || !t.getEffectiveFrom().isAfter(jDate)))
                    .filter(t -> (t.getEffectiveTo() == null || !t.getEffectiveTo().isBefore(jDate)))
                    .toList();
            log.debug("Trains served from Elasticsearch for from={}, to={}", fromStation, toStation);
            return trains;
        } catch (Exception e) {
            log.warn("ES train search failed, falling back to DB for from={}, to={}", fromStation, toStation);
        }
        return getTrainBetweenStationsFromDb(fromStation, toStation, jDate);
    }

    private List<Train> getTrainBetweenStationsFromDb(UUID fromStation, UUID toStation, LocalDate jDate) {
        String dayColumn = DAY_COLUMNS[jDate.getDayOfWeek().getValue() - 1];

        String sql = """
                SELECT DISTINCT t.id, t.name, t.train_number_up, t.train_number_down, t.effective_from, t.effective_to
                FROM train t
                JOIN station_train st_from ON st_from.train_id = t.id AND st_from.station_id = ?
                JOIN station_train st_to ON st_to.train_id = t.id AND st_to.station_id = ?
                WHERE st_from.station_order < st_to.station_order
                  AND st_from.""" + dayColumn + """
                  = true
                  AND (t.effective_from IS NULL OR t.effective_from <= ?)
                  AND (t.effective_to IS NULL OR t.effective_to >= ?)
                """;

        List<Train> trains = new ArrayList<>();
        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, fromStation);
            ps.setObject(2, toStation);
            ps.setDate(3, java.sql.Date.valueOf(jDate));
            ps.setDate(4, java.sql.Date.valueOf(jDate));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Train train = new Train();
                    train.setId(rs.getObject("id", java.util.UUID.class));
                    train.setName(rs.getString("name"));
                    train.setTrainNumberUp(rs.getInt("train_number_up"));
                    train.setTrainNumberDown(rs.getInt("train_number_down"));
                    Date effFrom = rs.getDate("effective_from");
                    if (effFrom != null) {
                        train.setEffectiveFrom(((java.sql.Date) effFrom).toLocalDate());
                    }
                    Date effTo = rs.getDate("effective_to");
                    if (effTo != null) {
                        train.setEffectiveTo(((java.sql.Date) effTo).toLocalDate());
                    }
                    trains.add(train);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to fetch trains between stations from={} to={}", fromStation, toStation, e);
            throw new RuntimeException("Failed to fetch trains between stations", e);
        }
        return trains;
    }

    @Override
    public List<Station> getAllStations(String prefix) {
        try {
            List<Station> stations = esSearchService.searchStations(prefix);
            log.debug("Stations served from Elasticsearch for prefix={}", prefix);
            return stations;
        } catch (Exception e) {
            log.warn("ES station search failed, falling back to DB for prefix={}", prefix);
        }
        return getAllStationsFromDb(prefix);
    }

    private List<Station> getAllStationsFromDb(String prefix) {
        String sql = """
                SELECT id, name, station_code
                FROM station
                WHERE LOWER(name) LIKE LOWER(?) OR LOWER(station_code) LIKE LOWER(?)
                ORDER BY name
                """;

        List<Station> stations = new ArrayList<>();
        String pattern = prefix + "%";
        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, pattern);
            ps.setString(2, pattern);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Station station = new Station();
                    station.setStationId(rs.getObject("id", java.util.UUID.class));
                    station.setName(rs.getString("name"));
                    station.setStationCode(rs.getString("station_code"));
                    stations.add(station);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to fetch stations with prefix={}", prefix, e);
            throw new RuntimeException("Failed to fetch stations", e);
        }
        return stations;
    }

    @Override
    public List<TrainSeatAvailability> getTrainAvailability(UUID trainId, Date journeyDate,
                                                            UUID fromStation, UUID toStation) {
        LocalDate jDate = new java.sql.Date(journeyDate.getTime()).toLocalDate();
        String journeyDateStr = jDate.toString();

        // Resolve station orders (needed for both cache and DB paths)
        short fromOrder;
        short toOrder;
        try (Connection conn = DataSourceUtil.getConnection()) {
            String stationOrderSql = """
                    SELECT st.station_order FROM station_train st
                    WHERE st.train_id = ? AND st.station_id = ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(stationOrderSql)) {
                ps.setObject(1, trainId);
                ps.setObject(2, fromStation);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("From station not found on this train");
                    fromOrder = rs.getShort("station_order");
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(stationOrderSql)) {
                ps.setObject(1, trainId);
                ps.setObject(2, toStation);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new RuntimeException("To station not found on this train");
                    toOrder = rs.getShort("station_order");
                }
            }
        } catch (SQLException e) {
            log.error("Failed to resolve station orders for trainId={}", trainId, e);
            throw new RuntimeException("Failed to resolve station orders", e);
        }

        // Try Redis cache per coach type, fallback to DB per coach on miss
        String[] coachTypes = {"AC1", "AC2", "SLEEPER", "GENERAL"};
        List<TrainSeatAvailability> result = new ArrayList<>();
        List<String> cacheMissCoachTypes = new ArrayList<>();

        for (String coachType : coachTypes) {
            AvailabilityCacheService.AvailabilitySnapshot snapshot =
                    availabilityCacheService.getAvailability(trainId, journeyDateStr, coachType, fromOrder, toOrder);

            if (snapshot.isCacheHit()) {
                TrainSeatAvailability availability = new TrainSeatAvailability();
                availability.setTrainId(trainId);
                TrainSeatAvailability.PerCategoryAvailability categoryAvailability =
                        new TrainSeatAvailability.PerCategoryAvailability();
                categoryAvailability.setCategory(coachType);
                categoryAvailability.setAvailableCapacity(snapshot.getAvailable());
                categoryAvailability.setWaitlistCount(snapshot.getWaitlisted());
                availability.setPerCategoryAvailability(categoryAvailability);
                result.add(availability);
            } else {
                cacheMissCoachTypes.add(coachType);
            }
        }

        if (cacheMissCoachTypes.isEmpty()) {
            log.info("Availability fully served from cache for trainId={}, date={}", trainId, journeyDateStr);
            return result;
        }

        // Fetch missing coach types from DB (return immediately to user)
        log.info("Cache miss for coachTypes={}, fetching from DB for trainId={}", cacheMissCoachTypes, trainId);
        List<TrainSeatAvailability> dbResults = getTrainAvailabilityFromDb(trainId, jDate, fromOrder, toOrder);

        for (TrainSeatAvailability dbAvail : dbResults) {
            String coachType = dbAvail.getPerCategoryAvailability().getCategory();
            if (cacheMissCoachTypes.contains(coachType)) {
                result.add(dbAvail);
            }
        }

        // Emit cache warm event asynchronously (Kafka consumer will populate Redis)
        emitCacheWarmEvent(trainId, journeyDateStr, cacheMissCoachTypes);

        return result;
    }

    private void emitCacheWarmEvent(UUID trainId, String journeyDate, List<String> coachTypes) {
        String outboxSql = """
                INSERT INTO booking_event_outbox (id, event_type, aggregate_id, aggregate_type, payload)
                VALUES (?::uuid, 'CACHE_WARM', ?, 'booking', ?::jsonb)
                """;

        String coachTypesJson = coachTypes.stream()
                .map(ct -> "\"" + ct + "\"")
                .toList().toString();
        String payload = String.format(
                "{\"trainId\":\"%s\",\"journeyDate\":\"%s\",\"coachTypes\":%s}",
                trainId, journeyDate, coachTypesJson);
        String aggregateKey = trainId + ":" + journeyDate;

        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(outboxSql)) {
            ps.setString(1, UUID.randomUUID().toString());
            ps.setString(2, aggregateKey);
            ps.setString(3, payload);
            ps.executeUpdate();
        } catch (SQLException e) {
            log.warn("Failed to emit CACHE_WARM event for trainId={}, date={}", trainId, journeyDate, e);
        }
    }

    private List<TrainSeatAvailability> getTrainAvailabilityFromDb(UUID trainId, LocalDate jDate,
                                                                    short fromOrder, short toOrder) {
        String sql = """
                SELECT c.coach_type,
                       SUM(c.seats) AS total_seats,
                       (SELECT COUNT(bd.booking_detail_id)
                        FROM booking_detail bd
                        JOIN booking b ON b.booking_id = bd.booking_id
                        WHERE b.train_id = ?
                          AND b.journey_date = ?
                          AND bd.status = 'CONFIRMED'
                          AND b.boarding_station_order < ?
                          AND b.arrival_station_order > ?
                          AND bd.seat_id IN (SELECT s.id FROM seat s WHERE s.coach_id IN (
                              SELECT c2.id FROM coach c2 WHERE c2.train_id = ? AND c2.coach_type = c.coach_type
                          ))
                       ) AS booked_seats,
                       (SELECT COUNT(bd.booking_detail_id)
                        FROM booking_detail bd
                        JOIN booking b ON b.booking_id = bd.booking_id
                        WHERE b.train_id = ?
                          AND b.journey_date = ?
                          AND bd.status = 'WAITLIST'
                          AND b.coach_type = c.coach_type
                          AND b.boarding_station_order < ?
                          AND b.arrival_station_order > ?
                       ) AS waitlist_count
                FROM coach c
                WHERE c.train_id = ?
                GROUP BY c.coach_type
                """;

        List<TrainSeatAvailability> result = new ArrayList<>();

        try (Connection conn = DataSourceUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, trainId);
            ps.setDate(2, java.sql.Date.valueOf(jDate));
            ps.setShort(3, toOrder);
            ps.setShort(4, fromOrder);
            ps.setObject(5, trainId);
            ps.setObject(6, trainId);
            ps.setDate(7, java.sql.Date.valueOf(jDate));
            ps.setShort(8, toOrder);
            ps.setShort(9, fromOrder);
            ps.setObject(10, trainId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TrainSeatAvailability availability = new TrainSeatAvailability();
                    availability.setTrainId(trainId);

                    TrainSeatAvailability.PerCategoryAvailability categoryAvailability =
                            new TrainSeatAvailability.PerCategoryAvailability();
                    categoryAvailability.setCategory(rs.getString("coach_type"));
                    int total = rs.getInt("total_seats");
                    int booked = rs.getInt("booked_seats");
                    int waitlist = rs.getInt("waitlist_count");
                    categoryAvailability.setAvailableCapacity(total - booked);
                    categoryAvailability.setWaitlistCount(waitlist);

                    availability.setPerCategoryAvailability(categoryAvailability);
                    result.add(availability);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to fetch availability from DB for trainId={}", trainId, e);
            throw new RuntimeException("Failed to fetch train availability", e);
        }
        return result;
    }
}
