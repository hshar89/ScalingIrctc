package org.learning.controller;

import org.learning.model.BookingCategory;
import org.learning.model.BookingRequest;
import org.learning.model.BookingResult;
import org.learning.model.BookingSummary;
import org.learning.model.CancelBookingRequest;
import org.learning.model.CancelBookingResult;
import org.learning.model.Gender;
import org.learning.model.Passenger;
import org.learning.model.PassengerSeatSelection;
import org.learning.model.SeatHoldRequest;
import org.learning.model.SeatHoldResult;
import org.learning.model.WaitingRoomResult;
import org.learning.service.IrctcBookingService;
import org.learning.service.IrctcBookingServiceImpl;
import org.learning.service.WaitingRoomService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/booking")
public class BookingController {

    private final IrctcBookingService bookingService = new IrctcBookingServiceImpl();
    private final WaitingRoomService waitingRoomService = new WaitingRoomService();

    @PostMapping("/hold")
    public ResponseEntity<?> initiateSeatHold(@RequestBody SeatHoldRequest request) {
        BookingCategory category = BookingCategory.valueOf(request.getBookingCategory());
        String coachType = request.getPassengers().get(0).getCoachType();

        if (category == BookingCategory.TATKAL && waitingRoomService.isTatkalWindowActive()) {
            WaitingRoomResult waitResult = waitingRoomService.joinQueue(
                    request.getUserId(), request.getTrainId(), request.getJourneyDate(), coachType);
            return ResponseEntity.status(202).body(waitResult);
        }

        return processHold(request);
    }

    @GetMapping("/hold/status")
    public ResponseEntity<WaitingRoomResult> checkHoldStatus(@RequestParam String waitroomId) {
        WaitingRoomResult result = waitingRoomService.checkStatus(waitroomId);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/hold/confirm")
    public ResponseEntity<?> confirmHold(@RequestBody SeatHoldRequest request) {
        String coachType = request.getPassengers().get(0).getCoachType();
        boolean ready = waitingRoomService.confirmAndRemove(
                request.getUserId(), request.getTrainId(), request.getJourneyDate(), coachType);

        if (!ready) {
            return ResponseEntity.status(409).body(
                    new SeatHoldResult(null, SeatHoldResult.Status.FAILED, "Not your turn yet or already confirmed."));
        }

        return processHold(request);
    }

    private ResponseEntity<?> processHold(SeatHoldRequest request) {
        Date journeyDate;
        try {
            journeyDate = new SimpleDateFormat("yyyy-MM-dd").parse(request.getJourneyDate());
        } catch (ParseException e) {
            throw new RuntimeException("Invalid date format. Use yyyy-MM-dd", e);
        }

        List<PassengerSeatSelection> passengers = request.getPassengers().stream()
                .map(p -> new PassengerSeatSelection(
                        new Passenger(p.getFirstName(), p.getLastName(), p.getAge(),
                                Gender.valueOf(p.getGender())),
                        PassengerSeatSelection.PreferredSeatType.valueOf(p.getPreferredSeatType()),
                        p.getCoachType()))
                .toList();

        SeatHoldResult result = bookingService.initiateSeatHold(
                request.getUserId(),
                request.getTrainId(),
                request.getFromStation(),
                request.getToStation(),
                journeyDate,
                passengers,
                BookingCategory.valueOf(request.getBookingCategory()));

        if (result.getSeatHoldStatus() == SeatHoldResult.Status.FAILED) {
            if (result.isRetryable()) {
                return ResponseEntity.status(503)
                        .header("Retry-After", "2")
                        .body(result);
            }
            return ResponseEntity.status(409).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping
    public ResponseEntity<BookingResult> bookSeats(@RequestBody BookingRequest request) {
        Date journeyDate;
        try {
            journeyDate = new SimpleDateFormat("yyyy-MM-dd").parse(request.getJourneyDate());
        } catch (ParseException e) {
            throw new RuntimeException("Invalid date format. Use yyyy-MM-dd", e);
        }

        List<PassengerSeatSelection> passengers = request.getPassengers().stream()
                .map(p -> new PassengerSeatSelection(
                        new Passenger(p.getFirstName(), p.getLastName(), p.getAge(),
                                Gender.valueOf(p.getGender())),
                        null,
                        p.getCoachType()))
                .toList();

        BookingResult result = bookingService.bookSeats(
                request.getUserId(),
                request.getTrainId(),
                request.getFromStation(),
                request.getToStation(),
                journeyDate,
                passengers,
                BookingCategory.valueOf(request.getBookingCategory()),
                request.getSeatHoldId(),
                request.getTransactionId(),
                request.getPaidAmount());

        if (result.getStatus() == BookingResult.Status.ERROR) {
            return ResponseEntity.status(409).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/cancel")
    public ResponseEntity<CancelBookingResult> cancelBooking(@RequestBody CancelBookingRequest request) {
        CancelBookingResult result = bookingService.cancelBooking(
                request.getUserId(),
                request.getBookingId(),
                request.getBookingPassengerIds());

        if (result.getStatus() == CancelBookingResult.Status.FAILED) {
            return ResponseEntity.status(409).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/my-bookings")
    public ResponseEntity<List<BookingSummary>> getUserBookings(@RequestParam UUID userId) {
        List<BookingSummary> bookings = bookingService.getUserBookings(userId);
        return ResponseEntity.ok(bookings);
    }
}
