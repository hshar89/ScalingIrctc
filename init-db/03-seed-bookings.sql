-- Seed data for testing waitlist promotion via Kafka consumer
-- Train: Mandore Express (b2c3d4e5-0001-4000-8000-000000000001)
-- Coach: AC1 (d4e5f6a7-0001-4000-8000-000000000001) - 18 seats
-- Journey Date: 2026-06-15
-- Stations: JU(1) → PPR(2) → MTD(3) → DNA(4) → MKN(5) → FL(6) → JP(7)

-- Users
INSERT INTO "user" (id, user_name, password, first_name, last_name, age, gender) VALUES
('f1f1f1f1-0001-4000-8000-000000000001', 'user1', '$2a$10$dummyhash1', 'Amit', 'Sharma', 30, 'M'),
('f1f1f1f1-0001-4000-8000-000000000002', 'user2', '$2a$10$dummyhash2', 'Priya', 'Singh', 28, 'F'),
('f1f1f1f1-0001-4000-8000-000000000003', 'user3', '$2a$10$dummyhash3', 'Rahul', 'Kumar', 35, 'M'),
('f1f1f1f1-0001-4000-8000-000000000004', 'user4', '$2a$10$dummyhash4', 'Neha', 'Verma', 25, 'F'),
('f1f1f1f1-0001-4000-8000-000000000005', 'user5', '$2a$10$dummyhash5', 'Vikram', 'Patel', 40, 'M');

-- Passengers
-- REMOVED: INSERT INTO passenger (passenger_id, user_id, first_name, last_name, age, gender) VALUES
('a1a1a1a1-0001-4000-8000-000000000001', 'f1f1f1f1-0001-4000-8000-000000000001', 'Amit', 'Sharma', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000002', 'f1f1f1f1-0001-4000-8000-000000000002', 'Priya', 'Singh', 28, 'F'),
('a1a1a1a1-0001-4000-8000-000000000003', 'f1f1f1f1-0001-4000-8000-000000000003', 'Rahul', 'Kumar', 35, 'M'),
('a1a1a1a1-0001-4000-8000-000000000004', 'f1f1f1f1-0001-4000-8000-000000000004', 'Neha', 'Verma', 25, 'F'),
('a1a1a1a1-0001-4000-8000-000000000005', 'f1f1f1f1-0001-4000-8000-000000000005', 'Vikram', 'Patel', 40, 'M');

-- Booking 1: Amit books seat 1, Jodhpur(1) → Jaipur(7) - CONFIRMED
INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount, boarding_station, arrival_station,
                     boarding_station_order, arrival_station_order, journey_date, train_id, coach_type, booking_type) VALUES
('b0b0b0b0-0001-4000-8000-000000000001', 'f1f1f1f1-0001-4000-8000-000000000001', NOW(), 1500.00,
 'a1b2c3d4-0001-4000-8000-000000000001', 'a1b2c3d4-0001-4000-8000-000000000007',
 1, 7, '2026-06-15', 'b2c3d4e5-0001-4000-8000-000000000001', 'AC1', 'GENERAL');

INSERT INTO booking_passenger (id, booking_id, first_name, last_name, age, gender, seat_id, status, waitlist_number) VALUES
('d0d0d0d0-0001-4000-8000-000000000001', 'b0b0b0b0-0001-4000-8000-000000000001',
 'a1a1a1a1-0001-4000-8000-000000000001', 'e5f6a7b8-0001-4000-8000-000000000001', 'CONFIRMED', NULL);

-- Booking 2: Priya books seat 2, Jodhpur(1) → Degana(4) - CONFIRMED
INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount, boarding_station, arrival_station,
                     boarding_station_order, arrival_station_order, journey_date, train_id, coach_type, booking_type) VALUES
('b0b0b0b0-0001-4000-8000-000000000002', 'f1f1f1f1-0001-4000-8000-000000000002', NOW(), 800.00,
 'a1b2c3d4-0001-4000-8000-000000000001', 'a1b2c3d4-0001-4000-8000-000000000004',
 1, 4, '2026-06-15', 'b2c3d4e5-0001-4000-8000-000000000001', 'AC1', 'GENERAL');

INSERT INTO booking_passenger (id, booking_id, first_name, last_name, age, gender, seat_id, status, waitlist_number) VALUES
('d0d0d0d0-0001-4000-8000-000000000002', 'b0b0b0b0-0001-4000-8000-000000000002',
 'a1a1a1a1-0001-4000-8000-000000000002', 'e5f6a7b8-0001-4000-8000-000000000002', 'CONFIRMED', NULL);

-- Booking 3: Rahul books seat 2, Degana(4) → Jaipur(7) - CONFIRMED (shares seat 2 with Priya on different segment)
INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount, boarding_station, arrival_station,
                     boarding_station_order, arrival_station_order, journey_date, train_id, coach_type, booking_type) VALUES
('b0b0b0b0-0001-4000-8000-000000000003', 'f1f1f1f1-0001-4000-8000-000000000003', NOW(), 900.00,
 'a1b2c3d4-0001-4000-8000-000000000004', 'a1b2c3d4-0001-4000-8000-000000000007',
 4, 7, '2026-06-15', 'b2c3d4e5-0001-4000-8000-000000000001', 'AC1', 'GENERAL');

INSERT INTO booking_passenger (id, booking_id, first_name, last_name, age, gender, seat_id, status, waitlist_number) VALUES
('d0d0d0d0-0001-4000-8000-000000000003', 'b0b0b0b0-0001-4000-8000-000000000003',
 'a1a1a1a1-0001-4000-8000-000000000003', 'e5f6a7b8-0001-4000-8000-000000000002', 'CONFIRMED', NULL);

-- Fill remaining seats (3-18) with full journey bookings to exhaust AC1
-- Using generated passengers for seats 3-18
INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount, boarding_station, arrival_station,
                     boarding_station_order, arrival_station_order, journey_date, train_id, coach_type, booking_type) VALUES
('b0b0b0b0-0001-4000-8000-000000000004', 'f1f1f1f1-0001-4000-8000-000000000001', NOW(), 24000.00,
 'a1b2c3d4-0001-4000-8000-000000000001', 'a1b2c3d4-0001-4000-8000-000000000007',
 1, 7, '2026-06-15', 'b2c3d4e5-0001-4000-8000-000000000001', 'AC1', 'GENERAL');

-- REMOVED: INSERT INTO passenger (passenger_id, user_id, first_name, last_name, age, gender) VALUES
('a1a1a1a1-0001-4000-8000-000000000010', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P03', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000011', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P04', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000012', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P05', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000013', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P06', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000014', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P07', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000015', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P08', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000016', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P09', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000017', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P10', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000018', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P11', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000019', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P12', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000020', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P13', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000021', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P14', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000022', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P15', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000023', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P16', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000024', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P17', 30, 'M'),
('a1a1a1a1-0001-4000-8000-000000000025', 'f1f1f1f1-0001-4000-8000-000000000001', 'Filler', 'P18', 30, 'M');

INSERT INTO booking_passenger (id, booking_id, first_name, last_name, age, gender, seat_id, status, waitlist_number) VALUES
('d0d0d0d0-0001-4000-8000-000000000010', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000010', 'e5f6a7b8-0001-4000-8000-000000000003', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000011', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000011', 'e5f6a7b8-0001-4000-8000-000000000004', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000012', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000012', 'e5f6a7b8-0001-4000-8000-000000000005', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000013', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000013', 'e5f6a7b8-0001-4000-8000-000000000006', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000014', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000014', 'e5f6a7b8-0001-4000-8000-000000000007', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000015', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000015', 'e5f6a7b8-0001-4000-8000-000000000008', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000016', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000016', 'e5f6a7b8-0001-4000-8000-000000000009', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000017', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000017', 'e5f6a7b8-0001-4000-8000-000000000010', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000018', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000018', 'e5f6a7b8-0001-4000-8000-000000000011', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000019', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000019', 'e5f6a7b8-0001-4000-8000-000000000012', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000020', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000020', 'e5f6a7b8-0001-4000-8000-000000000013', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000021', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000021', 'e5f6a7b8-0001-4000-8000-000000000014', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000022', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000022', 'e5f6a7b8-0001-4000-8000-000000000015', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000023', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000023', 'e5f6a7b8-0001-4000-8000-000000000016', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000024', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000024', 'e5f6a7b8-0001-4000-8000-000000000017', 'CONFIRMED', NULL),
('d0d0d0d0-0001-4000-8000-000000000025', 'b0b0b0b0-0001-4000-8000-000000000004', 'a1a1a1a1-0001-4000-8000-000000000025', 'e5f6a7b8-0001-4000-8000-000000000018', 'CONFIRMED', NULL);

-- Waitlisted bookings (AC1 is full for full journey, these passengers couldn't get seats)

-- WL1: Neha wants Jodhpur(1) → Jaipur(7) - full overlap with seat 1
INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount, boarding_station, arrival_station,
                     boarding_station_order, arrival_station_order, journey_date, train_id, coach_type, booking_type) VALUES
('b0b0b0b0-0001-4000-8000-000000000005', 'f1f1f1f1-0001-4000-8000-000000000004', NOW(), 1500.00,
 'a1b2c3d4-0001-4000-8000-000000000001', 'a1b2c3d4-0001-4000-8000-000000000007',
 1, 7, '2026-06-15', 'b2c3d4e5-0001-4000-8000-000000000001', 'AC1', 'GENERAL');

INSERT INTO booking_passenger (id, booking_id, first_name, last_name, age, gender, seat_id, status, waitlist_number) VALUES
('d0d0d0d0-0001-4000-8000-000000000030', 'b0b0b0b0-0001-4000-8000-000000000005',
 'a1a1a1a1-0001-4000-8000-000000000004', NULL, 'WAITLIST', 1);

-- WL2: Vikram wants Merta Road(3) → Phulera(6) - partial overlap
INSERT INTO booking (booking_id, booked_by, booking_date, booking_amount, boarding_station, arrival_station,
                     boarding_station_order, arrival_station_order, journey_date, train_id, coach_type, booking_type) VALUES
('b0b0b0b0-0001-4000-8000-000000000006', 'f1f1f1f1-0001-4000-8000-000000000005', NOW(), 600.00,
 'a1b2c3d4-0001-4000-8000-000000000003', 'a1b2c3d4-0001-4000-8000-000000000006',
 3, 6, '2026-06-15', 'b2c3d4e5-0001-4000-8000-000000000001', 'AC1', 'GENERAL');

INSERT INTO booking_passenger (id, booking_id, first_name, last_name, age, gender, seat_id, status, waitlist_number) VALUES
('d0d0d0d0-0001-4000-8000-000000000031', 'b0b0b0b0-0001-4000-8000-000000000006',
 'a1a1a1a1-0001-4000-8000-000000000005', NULL, 'WAITLIST', 2);

-- Summary of test scenarios:
--
-- Scenario 1: Cancel Amit (booking 1, seat 1, segment 1→7)
--   → Seat 1 freed for full journey
--   → WL1 (Neha, segment 1→7): seat is free for her segment → PROMOTE to seat 1
--   → WL2 (Vikram, segment 3→6): would also fit but WL1 is first
--
-- Scenario 2: Cancel Priya (booking 2, seat 2, segment 1→4)
--   → Seat 2 freed for segment 1→4 only (Rahul still has it for 4→7)
--   → WL1 (Neha, segment 1→7): seat 2 NOT free for her segment (Rahul has 4→7 overlap) → SKIP
--   → WL2 (Vikram, segment 3→6): seat 2 NOT free (Rahul has 4→7, overlap with 3→6) → SKIP
--   → No promotion possible for seat 2 until Rahul also cancels
--
-- Test commands:
-- Cancel Amit:  POST /api/booking/cancel {"userId":"f1f1f1f1-0001-4000-8000-000000000001","bookingId":"b0b0b0b0-0001-4000-8000-000000000001","bookingDetailIds":["d0d0d0d0-0001-4000-8000-000000000001"]}
-- Cancel Priya: POST /api/booking/cancel {"userId":"f1f1f1f1-0001-4000-8000-000000000002","bookingId":"b0b0b0b0-0001-4000-8000-000000000002","bookingDetailIds":["d0d0d0d0-0001-4000-8000-000000000002"]}
