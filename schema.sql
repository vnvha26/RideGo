-- =====================================================================
-- RideGo Database Schema (PostgreSQL 16+)
-- Model: On-demand E-Vehicle Sharing with Free 10-min Reserve & QR Unlock
-- =====================================================================

BEGIN;

-- Shared trigger: automatic updated_at.
CREATE OR REPLACE FUNCTION touch_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- =====================================================================
-- 1. users - customer accounts
-- =====================================================================
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),                       -- E.164, e.g. +84912345678
    password_hash TEXT NOT NULL,             -- Argon2id / bcrypt, never plaintext
    full_name VARCHAR(150) NOT NULL,
    account_status VARCHAR(12) NOT NULL DEFAULT 'active'
        CHECK (account_status IN ('active', 'locked', 'deleted')),
    -- Anti-ghost-booking: locked for 24h after >= 3 cancelled/expired reservations in 24h.
    reserve_blocked_until TIMESTAMPTZ,
    email_verified_at TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_user_email_format CHECK (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
    CONSTRAINT chk_user_phone_format CHECK (phone IS NULL OR phone ~ '^\+?[0-9]{8,15}$'),
    CONSTRAINT chk_user_name_not_blank CHECK (length(btrim(full_name)) > 0),
    -- Deleting an account = anonymize email/phone/name in backend + set status.
    -- Trips/payments remain for accounting history.
    CONSTRAINT chk_user_deleted CHECK ((account_status = 'deleted') = (deleted_at IS NOT NULL))
);

CREATE UNIQUE INDEX uq_users_email_normalized ON users (lower(btrim(email)));
CREATE UNIQUE INDEX uq_users_phone ON users (phone) WHERE phone IS NOT NULL;

CREATE OR REPLACE FUNCTION users_before_write()
RETURNS TRIGGER AS $$
BEGIN
    NEW.email := lower(btrim(NEW.email));
    NEW.full_name := btrim(NEW.full_name);
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_users_before_write BEFORE INSERT OR UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION users_before_write();
CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 2. stations - pickup and return docks (cross-station return supported)
-- =====================================================================
CREATE TABLE stations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    address TEXT NOT NULL,
    latitude NUMERIC(9,6) NOT NULL,
    longitude NUMERIC(9,6) NOT NULL,
    phone VARCHAR(20),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_station_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_station_lng CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TRIGGER trg_stations_updated_at BEFORE UPDATE ON stations
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 3. vehicle_models - catalog & pricing rules (e.g. EcoRide S1, EcoBike C2)
-- =====================================================================
CREATE TABLE vehicle_models (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    brand VARCHAR(100) NOT NULL,
    model_name VARCHAR(150) NOT NULL,
    vehicle_type VARCHAR(25) NOT NULL
        CHECK (vehicle_type IN ('electric_motorbike', 'electric_bike', 'bicycle')),
    description TEXT,
    image_url TEXT,                          -- studio/catalog photo of this vehicle model
    max_range_km SMALLINT CHECK (max_range_km > 0),      -- e.g. 60 km
    max_speed_kmh SMALLINT CHECK (max_speed_kmh > 0),    -- e.g. 45 km/h
    hold_fee_vnd BIGINT NOT NULL DEFAULT 0 CHECK (hold_fee_vnd >= 0), -- charged only when the trip starts from a reservation
    rate_per_unit_vnd BIGINT NOT NULL CHECK (rate_per_unit_vnd > 0),
    billing_unit_minutes SMALLINT NOT NULL DEFAULT 15
        CHECK (billing_unit_minutes BETWEEN 1 AND 1440), -- e.g. 8.000đ / 15 phút
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_model_brand_name UNIQUE (brand, model_name)
);

CREATE TRIGGER trg_vehicle_models_updated_at BEFORE UPDATE ON vehicle_models
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 4. vehicles - physical units with QR code on handlebar
--    "Reserved" / "In use" states come from active reservations / ongoing trips.
-- =====================================================================
CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_id UUID NOT NULL REFERENCES vehicle_models(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT, -- current station
    vehicle_code VARCHAR(30) NOT NULL UNIQUE,   -- human-readable, e.g. EV-0012 (manual entry)
    qr_code VARCHAR(100) NOT NULL UNIQUE,       -- payload encoded in handlebar QR sticker
    license_plate VARCHAR(30) UNIQUE,           -- NULL for bikes without plate
    color VARCHAR(50),
    model_year SMALLINT CHECK (model_year BETWEEN 2015 AND 2100),
    battery_percent SMALLINT CHECK (battery_percent BETWEEN 0 AND 100),
    availability_status VARCHAR(15) NOT NULL DEFAULT 'ready'
        CHECK (availability_status IN ('ready', 'maintenance', 'unavailable', 'retired')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_vehicles_station_status ON vehicles (station_id, availability_status);
CREATE INDEX idx_vehicles_model ON vehicles (model_id);

CREATE TRIGGER trg_vehicles_updated_at BEFORE UPDATE ON vehicles
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 5. reservations - short-term vehicle hold (10 min) before QR unlock; hold fee is owed once confirmed
-- =====================================================================
CREATE TABLE reservations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_code VARCHAR(35) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT, -- snapshot at reserve time
    hold_minutes SMALLINT NOT NULL DEFAULT 10 CHECK (hold_minutes = 10),
    -- Fee snapshot charged as soon as the hold is confirmed: billed with the trip if converted,
    -- otherwise (cancelled/expired) paid on its own.
    hold_fee_vnd BIGINT NOT NULL DEFAULT 0 CHECK (hold_fee_vnd >= 0),
    status VARCHAR(15) NOT NULL DEFAULT 'active'
        CHECK (status IN ('active', 'converted', 'cancelled', 'expired')),
    expires_at TIMESTAMPTZ NOT NULL,
    converted_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    expired_at TIMESTAMPTZ,
    cancel_reason VARCHAR(255),
    -- TRUE when the vehicle became unavailable during the hold: fee waived, not counted as abandonment.
    cancelled_by_system BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_res_expires CHECK (expires_at > created_at),
    CONSTRAINT chk_res_converted CHECK ((status = 'converted') = (converted_at IS NOT NULL)),
    CONSTRAINT chk_res_cancelled CHECK ((status = 'cancelled') = (cancelled_at IS NOT NULL)),
    CONSTRAINT chk_res_expired CHECK ((status = 'expired') = (expired_at IS NOT NULL))
);

-- At most ONE active reservation per vehicle, and ONE per user.
CREATE UNIQUE INDEX uq_one_active_reservation_per_vehicle ON reservations (vehicle_id)
    WHERE status = 'active';
CREATE UNIQUE INDEX uq_one_active_reservation_per_user ON reservations (user_id)
    WHERE status = 'active';

CREATE INDEX idx_reservations_user_created ON reservations (user_id, created_at DESC);
CREATE INDEX idx_reservations_active_expires ON reservations (expires_at)
    WHERE status = 'active';
CREATE INDEX idx_reservations_user_abandon_24h ON reservations (user_id, created_at DESC)
    WHERE status IN ('cancelled', 'expired');

CREATE OR REPLACE FUNCTION reservations_before_write()
RETURNS TRIGGER AS $$
DECLARE
    v_user_status VARCHAR(12);
    v_blocked_until TIMESTAMPTZ;
    v_vehicle_station UUID;
    v_vehicle_status VARCHAR(15);
    v_station_active BOOLEAN;
    v_model_active BOOLEAN;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'active' THEN
            RAISE EXCEPTION 'New reservation must start as active (got %)', NEW.status
                USING ERRCODE = 'check_violation';
        END IF;

        -- 1) User must be active and not blocked from reserving.
        SELECT account_status, reserve_blocked_until
        INTO v_user_status, v_blocked_until
        FROM users WHERE id = NEW.user_id;

        IF v_user_status IS DISTINCT FROM 'active' THEN
            RAISE EXCEPTION 'User account is not active'
                USING ERRCODE = 'check_violation';
        END IF;
        IF v_blocked_until IS NOT NULL AND v_blocked_until > now() THEN
            RAISE EXCEPTION 'Reservation is blocked until % due to repeated cancellations/expirations', v_blocked_until
                USING ERRCODE = 'check_violation';
        END IF;

        -- 2) User cannot reserve while already on an ongoing trip.
        IF EXISTS (SELECT 1 FROM trips WHERE user_id = NEW.user_id AND status = 'ongoing') THEN
            RAISE EXCEPTION 'Cannot reserve a vehicle while another trip is ongoing'
                USING ERRCODE = 'check_violation';
        END IF;

        -- 3) Vehicle, station, and model must be ready & active, and match station_id.
        SELECT v.station_id, v.availability_status, s.is_active, vm.is_active
        INTO v_vehicle_station, v_vehicle_status, v_station_active, v_model_active
        FROM vehicles v
        JOIN stations s ON s.id = v.station_id
        JOIN vehicle_models vm ON vm.id = v.model_id
        WHERE v.id = NEW.vehicle_id;

        IF v_vehicle_status IS DISTINCT FROM 'ready'
           OR NOT COALESCE(v_station_active, FALSE)
           OR NOT COALESCE(v_model_active, FALSE) THEN
            RAISE EXCEPTION 'Vehicle % is not available for reservation', NEW.vehicle_id
                USING ERRCODE = 'check_violation';
        END IF;
        IF v_vehicle_station IS DISTINCT FROM NEW.station_id THEN
            RAISE EXCEPTION 'Vehicle % is not at station %', NEW.vehicle_id, NEW.station_id
                USING ERRCODE = 'check_violation';
        END IF;

        -- 4) Vehicle cannot be reserved while currently rented.
        IF EXISTS (SELECT 1 FROM trips WHERE vehicle_id = NEW.vehicle_id AND status = 'ongoing') THEN
            RAISE EXCEPTION 'Vehicle % is currently in an ongoing trip', NEW.vehicle_id
                USING ERRCODE = 'check_violation';
        END IF;

        RETURN NEW;
    END IF;

    -- UPDATE: immutable fields.
    IF NEW.user_id <> OLD.user_id OR NEW.vehicle_id <> OLD.vehicle_id
       OR NEW.station_id <> OLD.station_id OR NEW.reservation_code <> OLD.reservation_code
       OR NEW.hold_minutes <> OLD.hold_minutes
       -- The fee may only change to 0, and only when the system cancels an active hold.
       OR (NEW.hold_fee_vnd <> OLD.hold_fee_vnd
           AND NOT (NEW.hold_fee_vnd = 0 AND NEW.cancelled_by_system
                    AND OLD.status = 'active' AND NEW.status = 'cancelled'))
       OR NEW.expires_at <> OLD.expires_at THEN
        RAISE EXCEPTION 'Reservation core fields cannot be changed'
            USING ERRCODE = 'check_violation';
    END IF;

    IF NEW.status <> OLD.status THEN
        IF NOT (OLD.status = 'active' AND NEW.status IN ('converted', 'cancelled', 'expired')) THEN
            RAISE EXCEPTION 'Invalid reservation status transition % -> %', OLD.status, NEW.status
                USING ERRCODE = 'check_violation';
        END IF;
        IF NEW.status = 'converted' AND NEW.converted_at IS NULL THEN
            NEW.converted_at := now();
        ELSIF NEW.status = 'cancelled' AND NEW.cancelled_at IS NULL THEN
            NEW.cancelled_at := now();
        ELSIF NEW.status = 'expired' AND NEW.expired_at IS NULL THEN
            NEW.expired_at := now();
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Anti-ghost-booking: >= 3 cancelled/expired reservations within 24h -> block reserve for 24h.
CREATE OR REPLACE FUNCTION reservations_after_abandon()
RETURNS TRIGGER AS $$
DECLARE
    v_abandon_count INTEGER;
BEGIN
    SELECT count(*) INTO v_abandon_count
    FROM reservations
    WHERE user_id = NEW.user_id
      AND status IN ('cancelled', 'expired')
      AND NOT cancelled_by_system
      AND created_at >= now() - interval '24 hours';

    IF v_abandon_count >= 3 THEN
        UPDATE users
        SET reserve_blocked_until = GREATEST(
            COALESCE(reserve_blocked_until, now()),
            now() + interval '24 hours'
        )
        WHERE id = NEW.user_id;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_reservations_before_write BEFORE INSERT OR UPDATE ON reservations
    FOR EACH ROW EXECUTE FUNCTION reservations_before_write();
CREATE TRIGGER trg_reservations_after_abandon AFTER UPDATE OF status ON reservations
    FOR EACH ROW
    WHEN (OLD.status = 'active' AND NEW.status IN ('cancelled', 'expired') AND NOT NEW.cancelled_by_system)
    EXECUTE FUNCTION reservations_after_abandon();
CREATE TRIGGER trg_reservations_updated_at BEFORE UPDATE ON reservations
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- Vehicle leaves 'ready' while someone is holding it: cancel the hold and waive the fee.
CREATE OR REPLACE FUNCTION vehicles_release_hold()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE reservations
    SET status = 'cancelled',
        cancelled_by_system = TRUE,
        hold_fee_vnd = 0,
        cancel_reason = 'Xe chuyển bảo trì'
    WHERE vehicle_id = NEW.id
      AND status = 'active'
      AND expires_at > now();
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_vehicles_release_hold AFTER UPDATE OF availability_status ON vehicles
    FOR EACH ROW
    WHEN (OLD.availability_status = 'ready' AND NEW.availability_status <> 'ready')
    EXECUTE FUNCTION vehicles_release_hold();

-- =====================================================================
-- 6. trips - actual rentals started by scanning QR (with or without reservation)
-- =====================================================================
CREATE TABLE trips (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_code VARCHAR(35) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE RESTRICT,
    -- NULL if walk-up QR scan without prior reservation.
    reservation_id UUID UNIQUE REFERENCES reservations(id) ON DELETE RESTRICT,
    pickup_station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    return_station_id UUID REFERENCES stations(id) ON DELETE RESTRICT,
    started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at TIMESTAMPTZ,
    duration_minutes INTEGER CHECK (duration_minutes >= 0),
    pickup_battery_percent SMALLINT CHECK (pickup_battery_percent BETWEEN 0 AND 100),
    return_battery_percent SMALLINT CHECK (return_battery_percent BETWEEN 0 AND 100),
    -- Measured by the rider's phone GPS, sent once when the trip ends. NULL if not tracked.
    distance_meters INTEGER CHECK (distance_meters >= 0),
    route JSONB,  -- [[lat, lng], ...] in riding order
    -- Price snapshot copied from vehicle_models at unlock time (immutable).
    -- hold_fee_vnd = 0 for walk-up trips (reservation_id IS NULL).
    hold_fee_vnd BIGINT NOT NULL DEFAULT 0 CHECK (hold_fee_vnd >= 0),
    rate_per_unit_vnd BIGINT NOT NULL CHECK (rate_per_unit_vnd > 0),
    billing_unit_minutes SMALLINT NOT NULL DEFAULT 15
        CHECK (billing_unit_minutes BETWEEN 1 AND 1440),
    billable_units INTEGER CHECK (billable_units >= 0),
    surcharge_vnd BIGINT NOT NULL DEFAULT 0 CHECK (surcharge_vnd >= 0),
    total_fee_vnd BIGINT GENERATED ALWAYS AS (
        CASE
            WHEN billable_units IS NULL THEN NULL
            ELSE hold_fee_vnd + (billable_units * rate_per_unit_vnd) + surcharge_vnd
        END
    ) STORED,
    status VARCHAR(15) NOT NULL DEFAULT 'ongoing'
        CHECK (status IN ('ongoing', 'completed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_trip_ended_at CHECK ((status = 'completed') = (ended_at IS NOT NULL)),
    CONSTRAINT chk_trip_time_order CHECK (ended_at IS NULL OR ended_at >= started_at),
    CONSTRAINT chk_trip_return_station CHECK ((status = 'completed') = (return_station_id IS NOT NULL)),
    CONSTRAINT chk_trip_billable_units CHECK ((status = 'completed') = (billable_units IS NOT NULL)),
    CONSTRAINT chk_trip_duration CHECK ((status = 'completed') = (duration_minutes IS NOT NULL))
);

-- At most ONE ongoing trip per vehicle, and ONE per user.
CREATE UNIQUE INDEX uq_one_ongoing_trip_per_vehicle ON trips (vehicle_id)
    WHERE status = 'ongoing';
CREATE UNIQUE INDEX uq_one_ongoing_trip_per_user ON trips (user_id)
    WHERE status = 'ongoing';

CREATE INDEX idx_trips_user_started ON trips (user_id, started_at DESC);
CREATE INDEX idx_trips_vehicle_started ON trips (vehicle_id, started_at DESC);

CREATE OR REPLACE FUNCTION trips_before_write()
RETURNS TRIGGER AS $$
DECLARE
    v_user_status VARCHAR(12);
    v_vehicle_station UUID;
    v_vehicle_status VARCHAR(15);
    v_station_active BOOLEAN;
    v_model_active BOOLEAN;
    v_res_user UUID;
    v_res_vehicle UUID;
    v_res_status VARCHAR(15);
    v_return_station_active BOOLEAN;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'ongoing' THEN
            RAISE EXCEPTION 'New trip must start as ongoing (got %)', NEW.status
                USING ERRCODE = 'check_violation';
        END IF;

        -- 1) User must be active.
        SELECT account_status INTO v_user_status FROM users WHERE id = NEW.user_id;
        IF v_user_status IS DISTINCT FROM 'active' THEN
            RAISE EXCEPTION 'User account is not active'
                USING ERRCODE = 'check_violation';
        END IF;

        -- 2) Vehicle, pickup station, and model must be ready & active.
        SELECT v.station_id, v.availability_status, s.is_active, vm.is_active
        INTO v_vehicle_station, v_vehicle_status, v_station_active, v_model_active
        FROM vehicles v
        JOIN stations s ON s.id = v.station_id
        JOIN vehicle_models vm ON vm.id = v.model_id
        WHERE v.id = NEW.vehicle_id;

        IF v_vehicle_status IS DISTINCT FROM 'ready'
           OR NOT COALESCE(v_station_active, FALSE)
           OR NOT COALESCE(v_model_active, FALSE) THEN
            RAISE EXCEPTION 'Vehicle % is not available to unlock', NEW.vehicle_id
                USING ERRCODE = 'check_violation';
        END IF;
        IF v_vehicle_station IS DISTINCT FROM NEW.pickup_station_id THEN
            RAISE EXCEPTION 'Vehicle % is not at pickup station %', NEW.vehicle_id, NEW.pickup_station_id
                USING ERRCODE = 'check_violation';
        END IF;

        -- 3) Reservation check:
        --    - If started from a reservation, it must already be converted in this tx and match user+vehicle.
        --    - Regardless, block if another user holds an unexpired active reservation on this vehicle.
        IF NEW.reservation_id IS NOT NULL THEN
            SELECT user_id, vehicle_id, status
            INTO v_res_user, v_res_vehicle, v_res_status
            FROM reservations WHERE id = NEW.reservation_id;

            IF v_res_user IS DISTINCT FROM NEW.user_id
               OR v_res_vehicle IS DISTINCT FROM NEW.vehicle_id
               OR v_res_status IS DISTINCT FROM 'converted' THEN
                RAISE EXCEPTION 'Reservation % is invalid or not converted for this user/vehicle', NEW.reservation_id
                    USING ERRCODE = 'check_violation';
            END IF;
        END IF;

        IF EXISTS (
            SELECT 1 FROM reservations
            WHERE vehicle_id = NEW.vehicle_id
              AND status = 'active'
              AND expires_at > now()
        ) THEN
            RAISE EXCEPTION 'Vehicle % is currently reserved', NEW.vehicle_id
                USING ERRCODE = 'check_violation';
        END IF;

        RETURN NEW;
    END IF;

    -- UPDATE: immutable fields.
    IF NEW.trip_code <> OLD.trip_code OR NEW.user_id <> OLD.user_id
       OR NEW.vehicle_id <> OLD.vehicle_id
       OR NEW.reservation_id IS DISTINCT FROM OLD.reservation_id
       OR NEW.pickup_station_id <> OLD.pickup_station_id
       OR NEW.started_at <> OLD.started_at
       OR NEW.hold_fee_vnd <> OLD.hold_fee_vnd
       OR NEW.rate_per_unit_vnd <> OLD.rate_per_unit_vnd
       OR NEW.billing_unit_minutes <> OLD.billing_unit_minutes THEN
        RAISE EXCEPTION 'Trip identity, start time and rate snapshot cannot be changed'
            USING ERRCODE = 'check_violation';
    END IF;

    IF OLD.status = 'completed' THEN
        RAISE EXCEPTION 'Completed trip cannot be modified'
            USING ERRCODE = 'check_violation';
    END IF;

    IF NEW.status = 'completed' THEN
        SELECT is_active INTO v_return_station_active
        FROM stations WHERE id = NEW.return_station_id;

        IF NOT COALESCE(v_return_station_active, FALSE) THEN
            RAISE EXCEPTION 'Return station % is not active', NEW.return_station_id
                USING ERRCODE = 'check_violation';
        END IF;

        IF NEW.ended_at IS NULL THEN
            NEW.ended_at := now();
        END IF;
        IF NEW.duration_minutes IS NULL THEN
            NEW.duration_minutes := GREATEST(
                0,
                CEIL(EXTRACT(EPOCH FROM (NEW.ended_at - NEW.started_at)) / 60.0)
            )::INTEGER;
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Automatically move vehicle to return_station_id & refresh battery_percent on trip completion.
CREATE OR REPLACE FUNCTION trips_after_complete()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE vehicles
    SET station_id = NEW.return_station_id,
        battery_percent = COALESCE(NEW.return_battery_percent, battery_percent)
    WHERE id = NEW.vehicle_id;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_trips_before_write BEFORE INSERT OR UPDATE ON trips
    FOR EACH ROW EXECUTE FUNCTION trips_before_write();
CREATE TRIGGER trg_trips_after_complete AFTER UPDATE OF status ON trips
    FOR EACH ROW
    WHEN (OLD.status = 'ongoing' AND NEW.status = 'completed')
    EXECUTE FUNCTION trips_after_complete();
CREATE TRIGGER trg_trips_updated_at BEFORE UPDATE ON trips
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 7. payments - gateway attempts for a completed trip OR an unused hold fee (ready for VNPay/MoMo integration)
-- =====================================================================
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID REFERENCES trips(id) ON DELETE RESTRICT,
    reservation_id UUID REFERENCES reservations(id) ON DELETE RESTRICT,
    method VARCHAR(10) NOT NULL CHECK (method IN ('vnpay', 'momo')),
    amount_vnd BIGINT NOT NULL CHECK (amount_vnd > 0),
    status VARCHAR(16) NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'succeeded', 'failed', 'cancelled', 'refund_required')),
    provider_order_id VARCHAR(150) NOT NULL UNIQUE,   -- our id sent to gateway
    provider_transaction_id VARCHAR(150),             -- gateway's id, known after callback
    provider_response_code VARCHAR(20),
    failure_reason VARCHAR(255),
    paid_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_payment_target CHECK (num_nonnulls(trip_id, reservation_id) = 1),
    CONSTRAINT uq_payment_provider_txn UNIQUE (method, provider_transaction_id),
    CONSTRAINT chk_paid_at CHECK (
        (status IN ('succeeded', 'refund_required')) = (paid_at IS NOT NULL)
    ),
    CONSTRAINT chk_paid_has_txn CHECK (
        status NOT IN ('succeeded', 'refund_required') OR provider_transaction_id IS NOT NULL
    )
);

CREATE INDEX idx_payments_trip_created ON payments (trip_id, created_at DESC);
CREATE UNIQUE INDEX uq_one_successful_payment_per_trip ON payments (trip_id)
    WHERE status = 'succeeded';
CREATE UNIQUE INDEX uq_one_successful_payment_per_reservation ON payments (reservation_id)
    WHERE status = 'succeeded';
CREATE INDEX idx_payments_refund_required ON payments (created_at)
    WHERE status = 'refund_required';

CREATE OR REPLACE FUNCTION payments_check_trip()
RETURNS TRIGGER AS $$
DECLARE
    v_status VARCHAR(15);
    v_total BIGINT;
BEGIN
    -- Hold fee of a reservation that never became a trip.
    IF NEW.reservation_id IS NOT NULL THEN
        SELECT status, hold_fee_vnd INTO v_status, v_total
        FROM reservations WHERE id = NEW.reservation_id;

        IF v_status IS NULL OR v_status NOT IN ('cancelled', 'expired') THEN
            RAISE EXCEPTION 'Hold fee is only paid separately for cancelled/expired reservations (status: %)', v_status
                USING ERRCODE = 'check_violation';
        END IF;
        IF NEW.amount_vnd <> v_total THEN
            RAISE EXCEPTION 'Payment amount % does not match hold fee %', NEW.amount_vnd, v_total
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;

    SELECT status, total_fee_vnd INTO v_status, v_total
    FROM trips WHERE id = NEW.trip_id;

    IF v_status IS DISTINCT FROM 'completed' THEN
        RAISE EXCEPTION 'Cannot create payment for non-completed trip (status: %)', v_status
            USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.amount_vnd <> v_total THEN
        RAISE EXCEPTION 'Payment amount % does not match trip total %', NEW.amount_vnd, v_total
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payments_check_trip BEFORE INSERT OR UPDATE OF amount_vnd, trip_id, reservation_id
    ON payments FOR EACH ROW EXECUTE FUNCTION payments_check_trip();
CREATE TRIGGER trg_payments_updated_at BEFORE UPDATE ON payments
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 8. payment_events - raw IPN/webhook/return log (audit + idempotency)
-- =====================================================================
CREATE TABLE payment_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID REFERENCES payments(id) ON DELETE RESTRICT,
    provider VARCHAR(10) NOT NULL CHECK (provider IN ('vnpay', 'momo')),
    event_type VARCHAR(20) NOT NULL CHECK (event_type IN ('ipn', 'return', 'query')),
    idempotency_key VARCHAR(200) NOT NULL UNIQUE,
    signature_valid BOOLEAN NOT NULL,
    payload JSONB NOT NULL,
    processing_result VARCHAR(30),
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);

CREATE INDEX idx_payment_events_payment ON payment_events (payment_id, received_at);

-- =====================================================================
-- 9. reviews - one per completed trip
-- =====================================================================
CREATE TABLE reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL UNIQUE REFERENCES trips(id) ON DELETE RESTRICT,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE OR REPLACE FUNCTION reviews_check_trip()
RETURNS TRIGGER AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM trips WHERE id = NEW.trip_id AND status = 'completed') THEN
        RAISE EXCEPTION 'Only completed trips can be reviewed'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_reviews_check_trip BEFORE INSERT ON reviews
    FOR EACH ROW EXECUTE FUNCTION reviews_check_trip();
CREATE TRIGGER trg_reviews_updated_at BEFORE UPDATE ON reviews
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

COMMIT;
