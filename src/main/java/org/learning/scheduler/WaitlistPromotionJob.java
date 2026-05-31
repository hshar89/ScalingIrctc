package org.learning.scheduler;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.learning.util.DataSourceUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

//@Component
public class WaitlistPromotionJob {

    private static final Logger log = LoggerFactory.getLogger(WaitlistPromotionJob.class);

    private static final String FIND_CANCELLED_SEATS_SQL = """
            SELECT bd.seat_id, b.train_id, b.journey_date, b.coach_type,
                   b.boarding_station_order, b.arrival_station_order
            FROM booking_detail bd
            JOIN booking b ON b.booking_id = bd.booking_id
            WHERE bd.status = 'CANCELLED'
              AND bd.seat_id IS NOT NULL
              AND b.journey_date >= CURRENT_DATE
              AND NOT EXISTS (
                  SELECT 1 FROM booking_detail bd2
                  JOIN booking b2 ON b2.booking_id = bd2.booking_id
                  WHERE bd2.seat_id = bd.seat_id
                    AND bd2.status = 'CONFIRMED'
                    AND b2.train_id = b.train_id
                    AND b2.journey_date = b.journey_date
                    AND b2.boarding_station_order < b.arrival_station_order
                    AND b2.arrival_station_order > b.boarding_station_order
              )
            """;

    private static final String FIND_NEXT_WAITLISTED_SQL = """
            SELECT bd.booking_detail_id, bd.booking_id
            FROM booking_detail bd
            JOIN booking b ON b.booking_id = bd.booking_id
            WHERE bd.status = 'WAITLIST'
              AND b.train_id = ?::uuid
              AND b.journey_date = ?
              AND b.coach_type = ?
              AND b.boarding_station_order < ?
              AND b.arrival_station_order > ?
            ORDER BY bd.waitlist_number ASC
            LIMIT 1
            """;

    private static final String PROMOTE_SQL = """
            UPDATE booking_detail
            SET status = 'CONFIRMED', seat_id = ?::uuid, waitlist_number = NULL
            WHERE booking_detail_id = ?::uuid AND status = 'WAITLIST'
            """;

    @Scheduled(fixedDelay = 30000)
    @SchedulerLock(name = "waitlist_promotion", lockAtMostFor = "4m", lockAtLeastFor = "25s")
    public void promoteWaitlistedPassengers() {
        log.info("Starting waitlist promotion job");
        int promoted = 0;

        try (Connection conn = DataSourceUtil.getConnection()) {
            conn.setAutoCommit(false);

            try (PreparedStatement findSeats = conn.prepareStatement(FIND_CANCELLED_SEATS_SQL);
                 ResultSet rs = findSeats.executeQuery()) {

                while (rs.next()) {
                    UUID seatId = rs.getObject("seat_id", UUID.class);
                    UUID trainId = rs.getObject("train_id", UUID.class);
                    java.sql.Date journeyDate = rs.getDate("journey_date");
                    String coachType = rs.getString("coach_type");
                    short boardingOrder = rs.getShort("boarding_station_order");
                    short arrivalOrder = rs.getShort("arrival_station_order");

                    try (PreparedStatement findWaitlist = conn.prepareStatement(FIND_NEXT_WAITLISTED_SQL)) {
                        findWaitlist.setString(1, trainId.toString());
                        findWaitlist.setDate(2, journeyDate);
                        findWaitlist.setString(3, coachType);
                        findWaitlist.setShort(4, arrivalOrder);
                        findWaitlist.setShort(5, boardingOrder);

                        try (ResultSet wlRs = findWaitlist.executeQuery()) {
                            if (wlRs.next()) {
                                UUID bookingDetailId = wlRs.getObject("booking_detail_id", UUID.class);

                                try (PreparedStatement promote = conn.prepareStatement(PROMOTE_SQL)) {
                                    promote.setString(1, seatId.toString());
                                    promote.setString(2, bookingDetailId.toString());
                                    int updated = promote.executeUpdate();
                                    if (updated > 0) {
                                        promoted++;
                                        log.info("Promoted bookingDetailId={} to seat={}", bookingDetailId, seatId);
                                    }
                                }
                            }
                        }
                    }
                }

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                log.error("Error during waitlist promotion", e);
            }
        } catch (SQLException e) {
            log.error("Failed to get connection for waitlist promotion", e);
        }

        log.info("Waitlist promotion complete. Promoted {} passengers.", promoted);
    }
}
