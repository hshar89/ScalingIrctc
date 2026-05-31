package org.learning.service;

import org.learning.model.BookingCategory;
import org.learning.model.BookingResult;
import org.learning.model.BookingSummary;
import org.learning.model.CancelBookingResult;
import org.learning.model.PassengerSeatSelection;
import org.learning.model.PaymentResult;
import org.learning.model.PaymentStatus;
import org.learning.model.RefundResult;
import org.learning.model.SeatHoldResult;
import org.learning.util.DataSourceUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

public class IrctcBookingServiceImpl implements IrctcBookingService {

    private static final Logger log = LoggerFactory.getLogger(IrctcBookingServiceImpl.class);
    private final PaymentService paymentService = new MockPaymentService();
    private final SeatLockService seatLockService = new SeatLockService();

    @Override
    public BookingResult bookSeats(UUID userId, UUID trainId, String fromStation, String toStation, Date dateOfJourney,
                                   List<PassengerSeatSelection> passengers,
                                   BookingCategory bookingCategory, UUID seatHoldId,
                                   String transactionId, BigDecimal paidAmount) {
        LocalDate jDate = new java.sql.Date(dateOfJourney.getTime()).toLocalDate();
        Connection conn = null;

        String seatHoldSql = """
                SELECT sh.seat_id, sh.status, sh.boarding_station_order, sh.arrival_station_order
                FROM seat_hold sh
                WHERE sh.hold_group_id = ?::uuid AND sh.user_id = ?::uuid AND sh.expires_at > NOW()
                ORDER BY sh.status
                """;

        String extendHoldSql = """
                UPDATE seat_hold SET expires_at = NOW() + INTERVAL '1 minute'
                WHERE hold_group_id = ?::uuid AND user_id = ?::uuid AND expires_at > NOW()
                """;

        String insertBookingSql = """
                INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount,
                                     boarding_station, arrival_station, boarding_station_order, arrival_station_order,
                                     journey_date, train_id, coach_type, booking_type)
                VALUES (?::uuid, ?::uuid, CURRENT_DATE, ?, ?::uuid, ?::uuid, ?, ?, ?, ?::uuid, ?, ?)
                """;

        String insertDetailSql = """
                INSERT INTO booking_detail (booking_detail_id, booking_id, passenger_id, seat_id, status, waitlist_number)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::uuid, ?, ?)
                """;

        String nextWaitlistNumberSql = """
                SELECT COALESCE(MAX(bd.waitlist_number), 0) + 1 AS next_wl
                FROM booking_detail bd
                JOIN booking b ON b.booking_id = bd.booking_id
                WHERE b.train_id = ?::uuid AND b.journey_date = ? AND b.coach_type = ?
                  AND bd.status = 'WAITLIST'
                  AND b.boarding_station_order < ? AND b.arrival_station_order > ?
                """;

        String seatHoldCleanUpSql = """
                DELETE FROM seat_hold WHERE hold_group_id = ?::uuid
                """;

        try {
            conn = DataSourceUtil.getConnection();
            conn.setAutoCommit(false);

            // Step 1a: Fetch held seats and station orders
            List<UUID> confirmedSeatIds = new ArrayList<>();
            int waitlistHoldCount = 0;
            short fromOrder = 0;
            short toOrder = 0;
            String coachType = null;
            try (PreparedStatement ps = conn.prepareStatement(seatHoldSql)) {
                ps.setString(1, seatHoldId.toString());
                ps.setString(2, userId.toString());

                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        fromOrder = rs.getShort("boarding_station_order");
                        toOrder = rs.getShort("arrival_station_order");
                        String holdStatus = rs.getString("status");
                        if ("HELD".equals(holdStatus)) {
                            confirmedSeatIds.add(rs.getObject("seat_id", UUID.class));
                        } else {
                            waitlistHoldCount++;
                        }
                    }
                }
            }

            int totalHoldRows = confirmedSeatIds.size() + waitlistHoldCount;

            // Extend hold to prevent expiry during booking insert
            int extendedRows = 0;
            if (totalHoldRows > 0) {
                try (PreparedStatement ps = conn.prepareStatement(extendHoldSql)) {
                    ps.setString(1, seatHoldId.toString());
                    ps.setString(2, userId.toString());
                    extendedRows = ps.executeUpdate();
                }
            }
            if (extendedRows == 0) {
                log.warn("Seat hold expired for holdGroupId={}, userId={}, initiating refund for txn={}",
                        seatHoldId, userId, transactionId);
                paymentService.initiateRefund(transactionId, paidAmount);
                return new BookingResult(null, BookingResult.Status.ERROR,
                        "Hold expired. Payment refunded. Retry with a fresh booking.");
            }

            if (totalHoldRows < passengers.size()) {
                log.warn("Insufficient hold rows for holdGroupId={}, holdRows={}, requested={}",
                        seatHoldId, totalHoldRows, passengers.size());
                try (PreparedStatement ps = conn.prepareStatement(seatHoldCleanUpSql)) {
                    ps.setString(1, seatHoldId.toString());
                    ps.executeUpdate();
                }
                conn.commit();
                paymentService.initiateRefund(transactionId, paidAmount);
                return new BookingResult(null, BookingResult.Status.ERROR,
                        "Hold mismatch. Payment refunded. Retry with a fresh booking.");
            }

            // Resolve coach type from seat_hold's confirmed seats (or from request for pure waitlist)
            if (!confirmedSeatIds.isEmpty()) {
                // Get coach type from the first held seat
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT c.coach_type FROM seat s JOIN coach c ON c.id = s.coach_id WHERE s.id = ?::uuid")) {
                    ps.setString(1, confirmedSeatIds.get(0).toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) coachType = rs.getString("coach_type");
                    }
                }
            }
            if (coachType == null) {
                coachType = passengers.get(0).getCoachType();
            }

            // Step 3: Get next waitlist number (if any waitlisted passengers)
            int nextWaitlistNumber = 0;
            if (waitlistHoldCount > 0) {
                try (PreparedStatement ps = conn.prepareStatement(nextWaitlistNumberSql)) {
                    ps.setString(1, trainId.toString());
                    ps.setDate(2, java.sql.Date.valueOf(jDate));
                    ps.setString(3, coachType);
                    ps.setShort(4, toOrder);
                    ps.setShort(5, fromOrder);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            nextWaitlistNumber = rs.getInt("next_wl");
                        }
                    }
                }
            }

            // Step 4: Insert booking
            UUID bookingId = UUID.randomUUID();
            try (PreparedStatement ps = conn.prepareStatement(insertBookingSql)) {
                ps.setString(1, bookingId.toString());
                ps.setString(2, userId.toString());
                ps.setBigDecimal(3, paidAmount);
                ps.setString(4, fromStation);
                ps.setString(5, toStation);
                ps.setShort(6, fromOrder);
                ps.setShort(7, toOrder);
                ps.setDate(8, java.sql.Date.valueOf(jDate));
                ps.setString(9, trainId.toString());
                ps.setString(10, coachType);
                ps.setString(11, bookingCategory.name());
                ps.executeUpdate();
            }

            // Step 5: Resolve passengers and insert booking details
            int confirmedIndex = 0;
            int waitlistIndex = 0;
            try (PreparedStatement ps = conn.prepareStatement(insertDetailSql)) {
                for (int i = 0; i < passengers.size(); i++) {
                    PassengerSeatSelection pss = passengers.get(i);
                    UUID passengerId = getOrCreatePassenger(conn, userId,
                            pss.getPassenger().getFirstName(),
                            pss.getPassenger().getLastName(),
                            pss.getPassenger().getAge(),
                            pss.getPassenger().getGender().name());
                    ps.setString(1, UUID.randomUUID().toString());
                    ps.setString(2, bookingId.toString());
                    ps.setString(3, passengerId.toString());

                    if (confirmedIndex < confirmedSeatIds.size()) {
                        ps.setString(4, confirmedSeatIds.get(confirmedIndex).toString());
                        ps.setString(5, "CONFIRMED");
                        ps.setNull(6, java.sql.Types.INTEGER);
                        confirmedIndex++;
                    } else {
                        ps.setNull(4, java.sql.Types.OTHER);
                        ps.setString(5, "WAITLIST");
                        ps.setInt(6, nextWaitlistNumber + waitlistIndex);
                        waitlistIndex++;
                    }
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            try (PreparedStatement ps = conn.prepareStatement(seatHoldCleanUpSql)) {
                ps.setString(1, seatHoldId.toString());
                ps.executeUpdate();
            }

            // Write event to outbox (same transaction)
            String outboxSql = """
                    INSERT INTO booking_event_outbox (id, event_type, aggregate_id, aggregate_type, payload)
                    VALUES (?::uuid, 'BOOKING_CONFIRMED', ?, 'booking', ?::jsonb)
                    """;
            String aggregateKey = trainId + ":" + jDate + ":" + coachType;

            StringBuilder passengersJson = new StringBuilder("[");
            for (int i = 0; i < passengers.size(); i++) {
                if (i > 0) passengersJson.append(",");
                PassengerSeatSelection pss = passengers.get(i);
                String status = i < confirmedSeatIds.size() ? "CONFIRMED" : "WAITLIST";
                passengersJson.append(String.format(
                        "{\"name\":\"%s %s\",\"status\":\"%s\"}",
                        pss.getPassenger().getFirstName(), pss.getPassenger().getLastName(), status));
            }
            passengersJson.append("]");

            String payload = String.format(
                    "{\"bookingId\":\"%s\",\"userId\":\"%s\",\"trainId\":\"%s\",\"journeyDate\":\"%s\",\"coachType\":\"%s\",\"boardingStationOrder\":%d,\"arrivalStationOrder\":%d,\"confirmedCount\":%d,\"waitlistCount\":%d,\"amount\":%s,\"passengers\":%s}",
                    bookingId, userId, trainId, jDate, coachType,
                    fromOrder, toOrder, confirmedSeatIds.size(), waitlistHoldCount, paidAmount, passengersJson);
            try (PreparedStatement ps = conn.prepareStatement(outboxSql)) {
                ps.setString(1, UUID.randomUUID().toString());
                ps.setString(2, aggregateKey);
                ps.setString(3, payload);
                ps.executeUpdate();
            }
            conn.commit();
            return new BookingResult(bookingId.toString(), BookingResult.Status.SUCCESS);

        } catch (SQLException e) {
            log.error("SQLException during bookSeats for userId={}, holdGroupId={}, trainId={}",
                    userId, seatHoldId, trainId, e);
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignored) {}
            }
            paymentService.initiateRefund(transactionId, paidAmount);
            return new BookingResult(null, BookingResult.Status.ERROR,
                    "Booking failed due to a system error. Payment refunded.");
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {}
            }
        }
    }

    @Override
    public SeatHoldResult initiateSeatHold(UUID user_id, UUID train_id, String from_station, String to_station,
                                           Date dateOfJourney,
                                           List<PassengerSeatSelection> passengers, BookingCategory bookingCategory) {

        String coachType = passengers.get(0).getCoachType();
        LocalDate jDate = new java.sql.Date(dateOfJourney.getTime()).toLocalDate();
        Connection conn = null;

        String stationOrderSql = """
                SELECT st.station_order FROM station_train st
                WHERE st.train_id = ? AND st.station_id = ?::uuid
                """;

        String coachIdsSql = """
                SELECT c.id AS coach_id, c.seats
                FROM coach c
                WHERE c.train_id = ? AND c.coach_type = ?
                """;

        String insertSeatHoldSql = """
                INSERT INTO seat_hold (id, hold_group_id, seat_id, user_id,
                                     train_id, journey_date, boarding_station_order, arrival_station_order, status, held_at, expires_at)
                SELECT ?::uuid, ?::uuid, ?::uuid, ?::uuid, ?::uuid, ?, ?, ?, 'HELD', ?, ?
                WHERE NOT EXISTS (
                    SELECT 1 FROM seat_hold
                    WHERE seat_id = ?::uuid AND train_id = ?::uuid AND journey_date = ? AND expires_at > NOW()
                )
                """;

        String insertWaitlistHoldSql = """
                INSERT INTO seat_hold (id, hold_group_id, seat_id, user_id,
                                     train_id, journey_date, boarding_station_order, arrival_station_order, status, held_at, expires_at)
                VALUES (?::uuid, ?::uuid, NULL, ?::uuid, ?::uuid, ?, ?, ?, 'WAITLIST', ?, ?)
                """;

        String waitlistCountSql = """
                SELECT COUNT(bd.booking_detail_id) AS wl_count
                FROM booking_detail bd
                JOIN booking b ON b.booking_id = bd.booking_id
                WHERE b.train_id = ?::uuid
                  AND b.journey_date = ?
                  AND bd.status = 'WAITLIST'
                  AND b.coach_type = ?
                  AND b.boarding_station_order < ?
                  AND b.arrival_station_order > ?
                """;

        UUID holdGroupId = UUID.randomUUID();
        List<UUID> lockedSeats = List.of();

        try {
            conn = DataSourceUtil.getConnection();

            // Step 0: Resolve station orders
            short fromOrder;
            short toOrder;
            try (PreparedStatement ps = conn.prepareStatement(stationOrderSql)) {
                ps.setObject(1, train_id);
                ps.setString(2, from_station);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return new SeatHoldResult(null, SeatHoldResult.Status.FAILED, "From station not found on this train");
                    }
                    fromOrder = rs.getShort("station_order");
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(stationOrderSql)) {
                ps.setObject(1, train_id);
                ps.setString(2, to_station);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return new SeatHoldResult(null, SeatHoldResult.Status.FAILED, "To station not found on this train");
                    }
                    toOrder = rs.getShort("station_order");
                }
            }

            // Step 1: Get coach IDs and total capacity
            List<UUID> coachIds = new ArrayList<>();
            int totalSeats = 0;
            try (PreparedStatement ps = conn.prepareStatement(coachIdsSql)) {
                ps.setObject(1, train_id);
                ps.setString(2, coachType);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        coachIds.add(rs.getObject("coach_id", UUID.class));
                        totalSeats += rs.getInt("seats");
                    }
                }
            }

            if (coachIds.isEmpty()) {
                log.warn("No coaches of type {} found for trainId={}", coachType, train_id);
                return new SeatHoldResult(null, SeatHoldResult.Status.FAILED,
                        "No coaches of type " + coachType + " found");
            }

            // Step 2: Get candidate available seats (fetch 2x needed)
            int required = passengers.size();
            List<UUID> candidateSeats = selectAvailableSeats(conn, coachIds, jDate,
                    fromOrder, toOrder, train_id, coachType, required * 2);

            // Step 3: Determine how many can be confirmed vs waitlisted
            int seatsToConfirm = Math.min(candidateSeats.size(), required);
            int seatsToWaitlist = required - seatsToConfirm;

            // Step 4: If any need waitlisting, check waitlist capacity
            int maxWaitlist = (int) Math.ceil(totalSeats * 0.20);
            int currentWaitlist = 0;

            if (seatsToWaitlist > 0) {
                try (PreparedStatement ps = conn.prepareStatement(waitlistCountSql)) {
                    ps.setString(1, train_id.toString());
                    ps.setDate(2, java.sql.Date.valueOf(jDate));
                    ps.setString(3, coachType);
                    ps.setShort(4, toOrder);
                    ps.setShort(5, fromOrder);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            currentWaitlist = rs.getInt("wl_count");
                        }
                    }
                }

                if (currentWaitlist + seatsToWaitlist > maxWaitlist) {
                    log.warn("Train fully booked. trainId={}, coachType={}, waitlist={}/{}, needed={}",
                            train_id, coachType, currentWaitlist, maxWaitlist, seatsToWaitlist);
                    return new SeatHoldResult(null, SeatHoldResult.Status.FAILED,
                            "Train fully booked. No seats or waitlist available.");
                }
            }

            // Step 5: Acquire Redis locks on available seats
            if (seatsToConfirm > 0) {
                lockedSeats = seatLockService.tryLockSeats(candidateSeats, train_id,
                        jDate.toString(), user_id, holdGroupId, seatsToConfirm);

                if (lockedSeats.size() < seatsToConfirm) {
                    return new SeatHoldResult(null, SeatHoldResult.Status.FAILED,
                            "Could not lock enough seats. All candidates are held by other users.", true);
                }
            }

            // Step 6: Insert seat_hold rows in a transaction (HELD + WAITLIST)
            Instant now = Instant.now();
            Instant expiresAt = now.plus(5, ChronoUnit.MINUTES);
            conn.setAutoCommit(false);
            int insertedCount = 0;
            try {
                // Insert HELD rows (with seat_id)
                if (!lockedSeats.isEmpty()) {
                    try (PreparedStatement ps = conn.prepareStatement(insertSeatHoldSql)) {
                        for (UUID seatId : lockedSeats) {
                            ps.setString(1, UUID.randomUUID().toString());
                            ps.setString(2, holdGroupId.toString());
                            ps.setString(3, seatId.toString());
                            ps.setString(4, user_id.toString());
                            ps.setString(5, train_id.toString());
                            ps.setDate(6, java.sql.Date.valueOf(jDate));
                            ps.setShort(7, fromOrder);
                            ps.setShort(8, toOrder);
                            ps.setTimestamp(9, java.sql.Timestamp.from(now));
                            ps.setTimestamp(10, java.sql.Timestamp.from(expiresAt));
                            ps.setString(11, seatId.toString());
                            ps.setString(12, train_id.toString());
                            ps.setDate(13, java.sql.Date.valueOf(jDate));
                            ps.addBatch();
                        }
                        int[] results = ps.executeBatch();
                        for (int r : results) {
                            if (r > 0) insertedCount++;
                        }
                    }

                    if (insertedCount < lockedSeats.size()) {
                        conn.rollback();
                        log.warn("Some seat_hold inserts rejected by NOT EXISTS guard. Inserted={}, expected={}",
                                insertedCount, lockedSeats.size());
                        seatLockService.releaseSeats(lockedSeats, train_id, jDate.toString());
                        return new SeatHoldResult(null, SeatHoldResult.Status.FAILED,
                                "Some seats were already held. Please retry.", true);
                    }
                }

                // Insert WAITLIST rows (seat_id = NULL)
                if (seatsToWaitlist > 0) {
                    try (PreparedStatement ps = conn.prepareStatement(insertWaitlistHoldSql)) {
                        for (int i = 0; i < seatsToWaitlist; i++) {
                            ps.setString(1, UUID.randomUUID().toString());
                            ps.setString(2, holdGroupId.toString());
                            ps.setString(3, user_id.toString());
                            ps.setString(4, train_id.toString());
                            ps.setDate(5, java.sql.Date.valueOf(jDate));
                            ps.setShort(6, fromOrder);
                            ps.setShort(7, toOrder);
                            ps.setTimestamp(8, java.sql.Timestamp.from(now));
                            ps.setTimestamp(9, java.sql.Timestamp.from(expiresAt));
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                if (!lockedSeats.isEmpty()) {
                    seatLockService.releaseSeats(lockedSeats, train_id, jDate.toString());
                }
                return new SeatHoldResult(null, SeatHoldResult.Status.FAILED,
                        "Exceptions while holding seats. Please retry.", true);
            } finally {
                conn.setAutoCommit(true);
            }

            // Step 7: Release Redis locks (DB seat_hold is now the authority)
            if (!lockedSeats.isEmpty()) {
                seatLockService.releaseSeats(lockedSeats, train_id, jDate.toString());
            }

            boolean isWaitlisted = seatsToWaitlist > 0;
            return new SeatHoldResult(holdGroupId, SeatHoldResult.Status.SUCCESS,
                    isWaitlisted ? seatsToConfirm + " confirmed, " + seatsToWaitlist + " waitlisted" : null,
                    false, isWaitlisted, isWaitlisted ? currentWaitlist + 1 : null);

        } catch (SQLException e) {
            log.error("SQLException during initiateSeatHold for userId={}, trainId={}",
                    user_id, train_id, e);
            if (!lockedSeats.isEmpty() && train_id != null) {
                seatLockService.releaseSeats(lockedSeats, train_id, jDate.toString());
            }
            return new SeatHoldResult(null, SeatHoldResult.Status.FAILED,
                    "Failed to hold seats due to a system error.");
        } finally {
            if (conn != null) {
                try { conn.close(); } catch (SQLException ignored) {}
            }
        }
    }

    private UUID getOrCreatePassenger(Connection conn, UUID userId, String firstName,
                                      String lastName, int age, String gender) throws SQLException {

        String upsertSql = """
                WITH ins AS (
                    INSERT INTO passenger (passenger_id, user_id, first_name, last_name, age, gender)
                    VALUES (?::uuid, ?::uuid, ?, ?, ?, ?)
                    ON CONFLICT (user_id, first_name, last_name, age, gender) DO NOTHING
                    RETURNING passenger_id
                )
                SELECT passenger_id FROM ins
                UNION ALL
                SELECT passenger_id FROM passenger
                WHERE user_id = ?::uuid AND first_name = ? AND last_name = ? AND age = ? AND gender = ?
                LIMIT 1
                """;

        try (PreparedStatement ps = conn.prepareStatement(upsertSql)) {
            UUID newPassengerId = UUID.randomUUID();
            ps.setString(1, newPassengerId.toString());
            ps.setString(2, userId.toString());
            ps.setString(3, firstName);
            ps.setString(4, lastName);
            ps.setShort(5, (short) age);
            ps.setString(6, gender);

            ps.setString(7, userId.toString());
            ps.setString(8, firstName);
            ps.setString(9, lastName);
            ps.setShort(10, (short) age);
            ps.setString(11, gender);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getObject("passenger_id", UUID.class);
                }
            }
        }
        throw new RuntimeException("Failed to get or create passenger");
    }

    private List<UUID> selectAvailableSeats(Connection conn, List<UUID> coachIds,
                                            LocalDate jDate, short fromOrder,
                                            short toOrder, UUID trainId, String coachType, int count) throws SQLException {

        String sql = """
                SELECT s.id AS seat_id
                FROM seat s
                WHERE s.coach_id = ANY(?)
                  AND s.id NOT IN (
                      SELECT bd.seat_id FROM booking_detail bd
                      JOIN booking b ON b.booking_id = bd.booking_id
                      WHERE b.train_id = ?
                        AND b.journey_date = ?
                        AND b.coach_type = ?
                        AND bd.status != 'CANCELLED'
                        AND bd.seat_id IS NOT NULL
                        AND b.boarding_station_order < ?
                        AND b.arrival_station_order > ?
                  )
                  AND s.id NOT IN (
                      Select sh.seat_id FROM seat_hold sh
                      WHERE sh.train_id = ?
                        AND sh.journey_date = ?
                        AND sh.expires_at > NOW()
                        AND sh.boarding_station_order < ?
                        AND sh.arrival_station_order > ?
                  )
                ORDER BY s.seat_number
                LIMIT ?
                """;

        List<UUID> seatIds = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setArray(1, conn.createArrayOf("uuid", coachIds.toArray(new UUID[0])));
            ps.setObject(2, trainId);
            ps.setDate(3, java.sql.Date.valueOf(jDate));
            ps.setString(4, coachType);
            ps.setShort(5, toOrder);
            ps.setShort(6, fromOrder);
            ps.setObject(7, trainId);
            ps.setDate(8, java.sql.Date.valueOf(jDate));
            ps.setShort(9, toOrder);
            ps.setShort(10, fromOrder);
            ps.setInt(11, count);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    seatIds.add(rs.getObject("seat_id", UUID.class));
                }
            }
        }

        return seatIds;
    }

    @Override
    public CancelBookingResult cancelBooking(UUID userId, UUID bookingId, List<UUID> bookingDetailIds) {
        Connection conn = null;

        String verifyOwnershipSql = """
                SELECT b.booking_id, b.train_id, b.journey_date, b.coach_type,
                       b.boarding_station_order, b.arrival_station_order
                FROM booking b
                WHERE b.booking_id = ?::uuid AND b.booked_by = ?::uuid
                """;

        String cancelDetailsSql = """
                UPDATE booking_detail SET status = 'CANCELLED'
                WHERE booking_detail_id = ?::uuid
                  AND booking_id = ?::uuid
                  AND status IN ('CONFIRMED', 'WAITLIST')
                """;

        String refundAmountSql = """
                SELECT COALESCE(SUM(bp.amount), 0) AS refund_amount
                FROM booking_payment bp
                WHERE bp.booking_detail_id = ?::uuid AND bp.payment_status = 'SUCCESS'
                """;

        String markRefundInitiatedSql = """
                UPDATE booking_payment SET payment_status = 'REFUND_INITIATED'
                WHERE booking_detail_id = ?::uuid AND payment_status = 'SUCCESS'
                """;

        String markRefundedSql = """
                UPDATE booking_payment SET payment_status = 'REFUNDED'
                WHERE booking_detail_id = ?::uuid AND payment_status = 'REFUND_INITIATED'
                """;

        try {
            conn = DataSourceUtil.getConnection();
            conn.setAutoCommit(false);

            // Step 1: Verify booking ownership and fetch booking details
            UUID trainId = null;
            String journeyDate = null;
            String coachType = null;
            short boardingStationOrder = 0;
            short arrivalStationOrder = 0;
            try (PreparedStatement ps = conn.prepareStatement(verifyOwnershipSql)) {
                ps.setString(1, bookingId.toString());
                ps.setString(2, userId.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        conn.rollback();
                        return new CancelBookingResult(bookingId, CancelBookingResult.Status.FAILED,
                                "Booking not found or does not belong to this user.", 0, BigDecimal.ZERO);
                    }
                    trainId = rs.getObject("train_id", UUID.class);
                    journeyDate = rs.getDate("journey_date").toString();
                    coachType = rs.getString("coach_type");
                    boardingStationOrder = rs.getShort("boarding_station_order");
                    arrivalStationOrder = rs.getShort("arrival_station_order");
                }
            }

            // Step 2: Cancel each booking detail, calculate refund, mark REFUND_INITIATED
            int cancelledCount = 0;
            BigDecimal totalRefund = BigDecimal.ZERO;
            List<UUID> cancelledDetailIds = new ArrayList<>();

            for (UUID detailId : bookingDetailIds) {
                try (PreparedStatement ps = conn.prepareStatement(cancelDetailsSql)) {
                    ps.setString(1, detailId.toString());
                    ps.setString(2, bookingId.toString());
                    int updated = ps.executeUpdate();
                    if (updated > 0) {
                        cancelledCount++;
                        cancelledDetailIds.add(detailId);

                        // Calculate refund for this detail
                        try (PreparedStatement refundPs = conn.prepareStatement(refundAmountSql)) {
                            refundPs.setString(1, detailId.toString());
                            try (ResultSet rs = refundPs.executeQuery()) {
                                if (rs.next()) {
                                    totalRefund = totalRefund.add(rs.getBigDecimal("refund_amount"));
                                }
                            }
                        }

                        // Mark payment as REFUND_INITIATED (not REFUNDED yet)
                        try (PreparedStatement refundPs = conn.prepareStatement(markRefundInitiatedSql)) {
                            refundPs.setString(1, detailId.toString());
                            refundPs.executeUpdate();
                        }
                    }
                }
            }

            if (cancelledCount == 0) {
                conn.rollback();
                return new CancelBookingResult(bookingId, CancelBookingResult.Status.FAILED,
                        "No eligible booking details to cancel.", 0, BigDecimal.ZERO);
            }

            // Step 3: Write event to outbox (same transaction)
            String outboxSql = """
                    INSERT INTO booking_event_outbox (id, event_type, aggregate_id, aggregate_type, payload)
                    VALUES (?::uuid, 'BOOKING_CANCELLED', ?, 'booking', ?::jsonb)
                    """;
            String aggregateKey = trainId + ":" + journeyDate + ":" + coachType;
            String payload = String.format(
                    "{\"bookingId\":\"%s\",\"userId\":\"%s\",\"trainId\":\"%s\",\"journeyDate\":\"%s\",\"coachType\":\"%s\",\"boardingStationOrder\":%d,\"arrivalStationOrder\":%d,\"cancelledDetailIds\":%s,\"refundAmount\":%s}",
                    bookingId, userId, trainId, journeyDate, coachType,
                    boardingStationOrder, arrivalStationOrder,
                    cancelledDetailIds.stream().map(id -> "\"" + id + "\"").toList(),
                    totalRefund);
            try (PreparedStatement ps = conn.prepareStatement(outboxSql)) {
                ps.setString(1, UUID.randomUUID().toString());
                ps.setString(2, aggregateKey);
                ps.setString(3, payload);
                ps.executeUpdate();
            }

            conn.commit();

            // Step 3: Initiate actual refund (outside transaction)
            if (totalRefund.compareTo(BigDecimal.ZERO) > 0) {
                try {
                    RefundResult refundResult = paymentService.initiateRefund(null, totalRefund);
                    boolean refunded = false;

                    if (refundResult.getStatus() == RefundResult.Status.SUCCESS) {
                        refunded = true;
                    } else if (refundResult.getStatus() == RefundResult.Status.PENDING) {
                        for (int attempt = 0; attempt < 3; attempt++) {
                            Thread.sleep(500);
                            PaymentStatus pollResult = paymentService.checkStatus(refundResult.getRefundTransactionId());
                            if (pollResult.getStatus() == PaymentResult.Status.SUCCESS) {
                                refunded = true;
                                break;
                            }
                        }
                    }

                    if (refunded) {
                        try (Connection refundConn = DataSourceUtil.getConnection()) {
                            try (PreparedStatement ps = refundConn.prepareStatement(markRefundedSql)) {
                                for (UUID detailId : cancelledDetailIds) {
                                    ps.setString(1, detailId.toString());
                                    ps.addBatch();
                                }
                                ps.executeBatch();
                            }
                        }
                    } else {
                        log.warn("Refund not confirmed for bookingId={}. Status={}. Left as REFUND_INITIATED.",
                                bookingId, refundResult.getStatus());
                    }
                } catch (Exception e) {
                    log.warn("Refund failed for bookingId={}. Payments left as REFUND_INITIATED for retry.", bookingId, e);
                }
            }

            log.info("Cancelled {} booking details for bookingId={}, refund={}",
                    cancelledCount, bookingId, totalRefund);

            CancelBookingResult.Status status = cancelledCount == bookingDetailIds.size()
                    ? CancelBookingResult.Status.SUCCESS
                    : CancelBookingResult.Status.PARTIAL;

            return new CancelBookingResult(bookingId, status,
                    cancelledCount + " passenger(s) cancelled. Refund in progress.", cancelledCount, totalRefund);

        } catch (SQLException e) {
            log.error("SQLException during cancelBooking for userId={}, bookingId={}", userId, bookingId, e);
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignored) {}
            }
            return new CancelBookingResult(bookingId, CancelBookingResult.Status.FAILED,
                    "Cancellation failed due to a system error.", 0, BigDecimal.ZERO);
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {}
            }
        }
    }

    @Override
    public List<BookingSummary> getUserBookings(UUID userId) {
        String sql = """
                SELECT b.booking_id, t.name AS train_name, t.train_number_up,
                       s_from.name AS from_station, s_to.name AS to_station,
                       b.journey_date, b.coach_type, b.booking_type, b.booking_amount,
                       bd.booking_detail_id, p.first_name, p.last_name,
                       bd.status, seat.seat_number, bd.waitlist_number
                FROM booking b
                JOIN train t ON t.id = b.train_id
                JOIN station s_from ON s_from.id = b.boarding_station
                JOIN station s_to ON s_to.id = b.arrival_station
                JOIN booking_detail bd ON bd.booking_id = b.booking_id
                JOIN passenger p ON p.passenger_id = bd.passenger_id
                LEFT JOIN seat ON seat.id = bd.seat_id
                WHERE b.booked_by = ?::uuid
                ORDER BY b.journey_date DESC, b.booking_date DESC
                """;

        List<BookingSummary> bookings = new ArrayList<>();
        UUID currentBookingId = null;
        BookingSummary currentSummary = null;

        try (Connection conn = DataSourceUtil.getReadConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, userId.toString());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID bookingId = rs.getObject("booking_id", UUID.class);

                    if (!bookingId.equals(currentBookingId)) {
                        currentSummary = new BookingSummary();
                        currentSummary.setBookingId(bookingId);
                        currentSummary.setTrainName(rs.getString("train_name"));
                        currentSummary.setTrainNumberUp(rs.getInt("train_number_up"));
                        currentSummary.setFromStation(rs.getString("from_station"));
                        currentSummary.setToStation(rs.getString("to_station"));
                        currentSummary.setJourneyDate(rs.getDate("journey_date").toLocalDate());
                        currentSummary.setCoachType(rs.getString("coach_type"));
                        currentSummary.setBookingType(rs.getString("booking_type"));
                        currentSummary.setBookingAmount(rs.getBigDecimal("booking_amount"));
                        currentSummary.setPassengers(new ArrayList<>());
                        bookings.add(currentSummary);
                        currentBookingId = bookingId;
                    }

                    BookingSummary.PassengerDetail passenger = new BookingSummary.PassengerDetail(
                            rs.getObject("booking_detail_id", UUID.class),
                            rs.getString("first_name"),
                            rs.getString("last_name"),
                            rs.getString("status"),
                            rs.getObject("seat_number") != null ? rs.getInt("seat_number") : null,
                            rs.getObject("waitlist_number") != null ? rs.getInt("waitlist_number") : null
                    );
                    currentSummary.getPassengers().add(passenger);
                }
            }
        } catch (SQLException e) {
            log.error("Failed to fetch bookings for userId={}", userId, e);
            throw new RuntimeException("Failed to fetch bookings", e);
        }

        return bookings;
    }
}
