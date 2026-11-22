CREATE TABLE station (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    station_code VARCHAR(10) NOT NULL UNIQUE
);

CREATE TABLE platform (
    id UUID PRIMARY KEY,
    platform_number SMALLINT NOT NULL,
    station_id UUID REFERENCES station(id)
);

CREATE TABLE train (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    train_number_up INTEGER NOT NULL UNIQUE,
    train_number_down INTEGER NOT NULL UNIQUE,
    effective_from DATE,
    effective_to DATE
);

CREATE TABLE train_route (
    id UUID PRIMARY KEY,
    station_id UUID REFERENCES station(id),
    train_id UUID REFERENCES train(id),
    platform_id UUID REFERENCES platform(id),
    station_order SMALLINT NOT NULL,
    arrival_time TIME,
    departure_time TIME,
    distance_km INTEGER NOT NULL DEFAULT 0,
    runs_mon BOOLEAN NOT NULL DEFAULT true,
    runs_tue BOOLEAN NOT NULL DEFAULT true,
    runs_wed BOOLEAN NOT NULL DEFAULT true,
    runs_thu BOOLEAN NOT NULL DEFAULT true,
    runs_fri BOOLEAN NOT NULL DEFAULT true,
    runs_sat BOOLEAN NOT NULL DEFAULT true,
    runs_sun BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE coach (
    id UUID PRIMARY KEY,
    seats INTEGER NOT NULL,
    train_id UUID REFERENCES train(id),
    coach_type VARCHAR(10) NOT NULL CHECK (coach.coach_type IN ('AC2', 'SLEEPER', 'GENERAL', 'AC1')),
    has_tatkal BOOLEAN NOT NULL DEFAULT false,
    tatkal_quota INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE seat (
    id UUID PRIMARY KEY,
    seat_number SMALLINT NOT NULL,
    coach_id UUID REFERENCES coach(id),
    seat_type VARCHAR(10) NOT NULL CHECK (seat_type IN ('LOWER', 'MIDDLE', 'UPPER', 'SIDE_LOWER', 'SIDE_UPPER'))
);

CREATE TABLE "user" (
    id UUID PRIMARY KEY,
    user_name VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    age SMALLINT NOT NULL,
    gender VARCHAR(1) NOT NULL CHECK (gender IN ('M', 'F'))
);


CREATE TABLE booking (
    booking_id UUID PRIMARY KEY,
    booked_by UUID REFERENCES "user"(id),
    booking_date TIMESTAMPTZ NOT NULL,
    booking_amount NUMERIC(10,2) NOT NULL,
    boarding_station UUID REFERENCES station(id),
    arrival_station UUID REFERENCES station(id),
    boarding_station_order SMALLINT NOT NULL,
    arrival_station_order SMALLINT NOT NULL,
    journey_date DATE NOT NULL,
    train_id UUID REFERENCES train(id),
    coach_type VARCHAR(10) NOT NULL,
    booking_type VARCHAR(10) NOT NULL CHECK (booking_type IN ('TATKAL', 'GENERAL', 'PASS', 'PTO')),
    pnr VARCHAR(10) UNIQUE,
    confirmed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE booking_passenger (
    id UUID PRIMARY KEY,
    booking_id UUID REFERENCES booking(booking_id),
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    age SMALLINT NOT NULL,
    gender VARCHAR(1) NOT NULL CHECK (gender IN ('M', 'F')),
    seat_id UUID REFERENCES seat(id),
    status VARCHAR(10) NOT NULL CHECK (status IN ('CONFIRMED', 'RAC', 'WAITLIST', 'CANCELLED')),
    waitlist_number INTEGER
);

CREATE TABLE booking_payment (
    id UUID PRIMARY KEY,
    booking_id UUID REFERENCES booking(booking_id),
    booking_passenger_id UUID REFERENCES booking_passenger(id),
    amount NUMERIC(10,2) NOT NULL,
    payment_mode VARCHAR(20) NOT NULL CHECK (payment_mode IN ('UPI', 'CARD', 'NET_BANKING', 'WALLET')),
    payment_gateway VARCHAR(50) NOT NULL,
    payment_status VARCHAR(20) NOT NULL CHECK (payment_status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUND_INITIATED', 'REFUNDED')),
    transaction_id VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    initiated_at TIMESTAMPTZ DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    failure_reason TEXT,
    refund_id VARCHAR(100),
    refund_amount DECIMAL(10, 2),
    refund_initiated_at TIMESTAMPTZ,
    refund_completed_at TIMESTAMPTZ
);

CREATE TABLE seat_hold (
    id UUID PRIMARY KEY,
    hold_group_id UUID NOT NULL,
    seat_id UUID REFERENCES seat(id),
    user_id UUID REFERENCES "user"(id),
    train_id UUID REFERENCES train(id),
    journey_date DATE NOT NULL,
    boarding_station_order SMALLINT NOT NULL,
    arrival_station_order SMALLINT NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'HELD' CHECK (status IN ('HELD', 'WAITLIST')),
    held_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT NOW() + INTERVAL '5 minutes'
);

CREATE OR REPLACE FUNCTION update_booking_amount()
RETURNS TRIGGER AS $$
DECLARE
    target_booking_id UUID;
BEGIN
    IF TG_OP = 'DELETE' THEN
        target_booking_id := OLD.booking_id;
    ELSE
        target_booking_id := NEW.booking_id;
    END IF;

    UPDATE booking
    SET booking_amount = COALESCE(
        (SELECT SUM(amount) FROM booking_payment
         WHERE booking_id = target_booking_id AND payment_status = 'SUCCESS'),
        0
    )
    WHERE booking_id = target_booking_id;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_update_booking_amount
AFTER INSERT OR UPDATE OR DELETE ON booking_payment
FOR EACH ROW
EXECUTE FUNCTION update_booking_amount();

CREATE INDEX idx_booking_segment ON booking (train_id, journey_date, boarding_station_order, arrival_station_order);
CREATE INDEX idx_booking_passenger_seat ON booking_passenger (booking_id, seat_id, status);
CREATE INDEX idx_booking_passenger_waitlist ON booking_passenger (booking_id, status, waitlist_number) WHERE status = 'WAITLIST';
CREATE INDEX idx_seat_hold_train_date ON seat_hold (train_id, journey_date);
CREATE INDEX idx_seat_coach ON seat (coach_id, seat_number);
CREATE INDEX idx_coach_train ON coach (train_id, coach_type);
CREATE INDEX idx_train_route_lookup ON train_route (train_id, station_id);

CREATE TABLE shedlock (
    name VARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP NOT NULL,
    locked_at TIMESTAMP NOT NULL,
    locked_by VARCHAR(255) NOT NULL
);

CREATE TABLE booking_event_outbox (
    id UUID PRIMARY KEY,
    event_type VARCHAR(30) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    aggregate_type VARCHAR(30) NOT NULL DEFAULT 'booking',
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
