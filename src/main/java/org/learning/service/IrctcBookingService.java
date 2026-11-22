package org.learning.service;

import org.learning.model.BookingCategory;
import org.learning.model.BookingResult;
import org.learning.model.BookingSummary;
import org.learning.model.CancelBookingResult;
import org.learning.model.PassengerSeatSelection;
import org.learning.model.SeatHoldResult;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.UUID;

public interface IrctcBookingService {

    BookingResult bookSeats(UUID user_id, UUID train_id, String from_station, String to_station,
                            Date dateOfJounrey,
                            List<PassengerSeatSelection> passengers,
                            BookingCategory bookingCategory, UUID seatHoldId,
                            String transactionId, BigDecimal paidAmount);

    SeatHoldResult initiateSeatHold(UUID user_id, UUID train_id, String from_station, String to_station,
                                    Date dateOfJourney,
                                    List<PassengerSeatSelection> passengers,
                                    BookingCategory bookingCategory);

    CancelBookingResult cancelBooking(UUID userId, UUID bookingId, List<UUID> bookingPassengerIds);

    List<BookingSummary> getUserBookings(UUID userId);

}
