
BEGIN;
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Shared trigger: automatic updated_at.
CREATE OR REPLACE FUNCTION touch_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- =====================================================================
-- 1. users - customer accounts (no role column in this MVP)
-- =====================================================================
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(254) NOT NULL,
    phone VARCHAR(20),                       -- store normalized E.164, e.g. +84912345678
    password_hash TEXT NOT NULL,             -- Argon2id / bcrypt, never plaintext
    full_name VARCHAR(150) NOT NULL,
    account_status VARCHAR(12) NOT NULL DEFAULT 'active'
        CHECK (account_status IN ('active', 'locked', 'deleted')),
    email_verified_at TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_user_email_format CHECK (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
    CONSTRAINT chk_user_phone_format CHECK (phone IS NULL OR phone ~ '^\+?[0-9]{8,15}$'),
    CONSTRAINT chk_user_name_not_blank CHECK (length(btrim(full_name)) > 0),
    -- Deleting an account = anonymize email/phone/name in NestJS + set status.
    -- Bookings/payments stay for accounting history.
    CONSTRAINT chk_user_deleted CHECK ((account_status = 'deleted') = (deleted_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_users_email_normalized ON users (lower(btrim(email)));
CREATE UNIQUE INDEX uq_users_phone ON users (phone) WHERE phone IS NOT NULL;
CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 2. stations - pickup and return at the same station in this MVP
-- =====================================================================
CREATE TABLE stations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    address TEXT NOT NULL,
    latitude NUMERIC(9,6),
    longitude NUMERIC(9,6),
    open_time TIME,                          -- local time (Asia/Ho_Chi_Minh); NULL = 24/7
    close_time TIME,
    phone VARCHAR(20),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_station_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_station_lng CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_station_pair_coords CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT chk_station_hours CHECK (
        (open_time IS NULL AND close_time IS NULL)
        OR (open_time IS NOT NULL AND close_time IS NOT NULL AND close_time > open_time)
    )
);
CREATE TRIGGER trg_stations_updated_at BEFORE UPDATE ON stations
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 3. vehicle_models - catalog entry (e.g. Honda Vision)
-- =====================================================================
CREATE TABLE vehicle_models (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    brand VARCHAR(100) NOT NULL,
    model_name VARCHAR(150) NOT NULL,
    vehicle_type VARCHAR(20) NOT NULL
        CHECK (vehicle_type IN ('motorbike', 'scooter', 'electric_bike')),
    description TEXT,
    seats SMALLINT NOT NULL DEFAULT 2 CHECK (seats BETWEEN 1 AND 3),
    hourly_rate_vnd BIGINT NOT NULL CHECK (hourly_rate_vnd > 0),
    daily_rate_vnd BIGINT NOT NULL CHECK (daily_rate_vnd > 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_model_brand_name UNIQUE (brand, model_name)
);
CREATE TRIGGER trg_vehicle_models_updated_at BEFORE UPDATE ON vehicle_models
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 4. vehicles - physical units, each with its own calendar
-- =====================================================================
CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_id UUID NOT NULL REFERENCES vehicle_models(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    license_plate VARCHAR(30) NOT NULL UNIQUE,
    color VARCHAR(50),
    model_year SMALLINT CHECK (model_year BETWEEN 1990 AND 2100),
    battery_percent SMALLINT CHECK (battery_percent BETWEEN 0 AND 100),  -- electric only
    -- Whether the unit may be offered at all. "Currently rented" comes from bookings.
    availability_status VARCHAR(15) NOT NULL DEFAULT 'ready'
        CHECK (availability_status IN ('ready', 'unavailable', 'retired')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_vehicles_station_status ON vehicles (station_id, availability_status);
CREATE INDEX idx_vehicles_model ON vehicles (model_id);
CREATE TRIGGER trg_vehicles_updated_at BEFORE UPDATE ON vehicles
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 5. vehicle_images - real photos of ONE physical vehicle (its own color,
--    condition, plate). sort_order = 0 is the cover photo.
-- =====================================================================
CREATE TABLE vehicle_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    sort_order SMALLINT NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- DEFERRABLE so images can be reordered in one transaction (swap 0 <-> 1).
    CONSTRAINT uq_vehicle_image_order UNIQUE (vehicle_id, sort_order)
        DEFERRABLE INITIALLY DEFERRED
);

-- =====================================================================
-- 6. bookings - ONE physical vehicle over [start_at, end_at)
--    The slot actually blocked is [start_at, blocked_until) where
--    blocked_until = end_at + buffer_minutes (cleaning / charging / late return).
-- =====================================================================
CREATE TABLE bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_code VARCHAR(35) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    start_at TIMESTAMPTZ NOT NULL,
    end_at TIMESTAMPTZ NOT NULL,
    buffer_minutes SMALLINT NOT NULL DEFAULT 30 CHECK (buffer_minutes BETWEEN 0 AND 240),
    blocked_until TIMESTAMPTZ NOT NULL,      -- filled by trigger, do not set manually
    actual_pickup_at TIMESTAMPTZ,
    actual_return_at TIMESTAMPTZ,
    -- Price snapshot, recalculated by backend (never trust the client).
    rate_unit VARCHAR(10) NOT NULL CHECK (rate_unit IN ('hour', 'day')),
    billable_units INTEGER NOT NULL CHECK (billable_units >= 1),
    unit_rate_vnd BIGINT NOT NULL CHECK (unit_rate_vnd > 0),
    total_fee_vnd BIGINT GENERATED ALWAYS AS (billable_units * unit_rate_vnd) STORED,
    status VARCHAR(20) NOT NULL DEFAULT 'pending_payment'
        CHECK (status IN ('pending_payment', 'confirmed', 'ongoing',
                          'completed', 'cancelled', 'expired')),
    payment_deadline TIMESTAMPTZ NOT NULL,   -- hold expires here if still unpaid
    confirmed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    cancel_reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_booking_times CHECK (end_at > start_at),
    CONSTRAINT chk_blocked_until CHECK (blocked_until >= end_at),
    CONSTRAINT chk_payment_deadline CHECK (payment_deadline > created_at),
    CONSTRAINT chk_actual_times CHECK (
        actual_return_at IS NULL OR actual_pickup_at IS NULL
        OR actual_return_at >= actual_pickup_at
    ),
    -- Status must agree with the timestamp columns.
    CONSTRAINT chk_confirmed_at CHECK (
        status NOT IN ('confirmed', 'ongoing', 'completed') OR confirmed_at IS NOT NULL
    ),
    CONSTRAINT chk_pickup_required CHECK (
        status NOT IN ('ongoing', 'completed') OR actual_pickup_at IS NOT NULL
    ),
    CONSTRAINT chk_return_required CHECK (
        (status = 'completed') = (actual_return_at IS NOT NULL)
    ),
    CONSTRAINT chk_cancelled_at CHECK ((status = 'cancelled') = (cancelled_at IS NOT NULL))
);

-- No double booking, including the buffer, even under concurrent requests.
-- cancelled / expired bookings release the slot.
ALTER TABLE bookings ADD CONSTRAINT ex_booking_no_overlapping_vehicle
    EXCLUDE USING gist (
        vehicle_id WITH =,
        tstzrange(start_at, blocked_until, '[)') WITH &&
    )
    WHERE (status IN ('pending_payment', 'confirmed', 'ongoing', 'completed'));

-- Anti-hoarding: a customer may hold at most ONE unpaid booking at a time.
CREATE UNIQUE INDEX uq_one_pending_booking_per_customer ON bookings (customer_id)
    WHERE status = 'pending_payment';

CREATE INDEX idx_booking_customer_created ON bookings (customer_id, created_at DESC);
CREATE INDEX idx_booking_pending_deadline ON bookings (payment_deadline)
    WHERE status = 'pending_payment';
CREATE INDEX idx_booking_ongoing_vehicle ON bookings (vehicle_id, blocked_until)
    WHERE status = 'ongoing';
CREATE INDEX idx_booking_status_start ON bookings (status, start_at);

-- Booking trigger: blocked_until, station check, allowed status transitions.
CREATE OR REPLACE FUNCTION bookings_before_write()
RETURNS TRIGGER AS $$
DECLARE
    v_station UUID;
BEGIN
    NEW.blocked_until := NEW.end_at + make_interval(mins => NEW.buffer_minutes);

    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'pending_payment' THEN
            RAISE EXCEPTION 'New booking must start as pending_payment (got %)', NEW.status
                USING ERRCODE = 'check_violation';
        END IF;
        -- Pickup station must be where the vehicle currently is.
        -- Checked on INSERT only, so moving a vehicle later never breaks history.
        SELECT station_id INTO v_station FROM vehicles WHERE id = NEW.vehicle_id;
        IF v_station IS DISTINCT FROM NEW.station_id THEN
            RAISE EXCEPTION 'Vehicle % is not at station %', NEW.vehicle_id, NEW.station_id
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;

    -- UPDATE: immutable fields once created.
    IF NEW.customer_id <> OLD.customer_id OR NEW.vehicle_id <> OLD.vehicle_id
       OR NEW.station_id <> OLD.station_id OR NEW.booking_code <> OLD.booking_code THEN
        RAISE EXCEPTION 'customer, vehicle, station and booking_code cannot be changed'
            USING ERRCODE = 'check_violation';
    END IF;
    IF OLD.status <> 'pending_payment' AND (
         NEW.start_at <> OLD.start_at OR NEW.end_at <> OLD.end_at
         OR NEW.unit_rate_vnd <> OLD.unit_rate_vnd OR NEW.billable_units <> OLD.billable_units
         OR NEW.rate_unit <> OLD.rate_unit) THEN
        RAISE EXCEPTION 'Time and price are frozen after payment'
            USING ERRCODE = 'check_violation';
    END IF;

    IF NEW.status <> OLD.status THEN
        IF NOT (
            (OLD.status = 'pending_payment' AND NEW.status IN ('confirmed', 'cancelled', 'expired'))
         OR (OLD.status = 'confirmed'       AND NEW.status IN ('ongoing', 'cancelled'))
         OR (OLD.status = 'ongoing'         AND NEW.status = 'completed')
        ) THEN
            RAISE EXCEPTION 'Invalid booking status transition % -> %', OLD.status, NEW.status
                USING ERRCODE = 'check_violation';
        END IF;
        IF NEW.status = 'confirmed' AND NEW.confirmed_at IS NULL THEN
            NEW.confirmed_at := now();
        END IF;
        IF NEW.status = 'cancelled' AND NEW.cancelled_at IS NULL THEN
            NEW.cancelled_at := now();
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_bookings_before_write BEFORE INSERT OR UPDATE ON bookings
    FOR EACH ROW EXECUTE FUNCTION bookings_before_write();
CREATE TRIGGER trg_bookings_updated_at BEFORE UPDATE ON bookings
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 7. payments - gateway attempts; one booking may have many attempts
-- =====================================================================
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE RESTRICT,
    method VARCHAR(10) NOT NULL CHECK (method IN ('vnpay', 'momo')),
    amount_vnd BIGINT NOT NULL CHECK (amount_vnd > 0),
    status VARCHAR(16) NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'succeeded', 'failed', 'cancelled',
                          'refund_required')),
    -- refund_required: money arrived but booking was already expired/cancelled.
    -- Must be handled manually until a refunds module exists.
    provider_order_id VARCHAR(150) NOT NULL UNIQUE,   -- our id sent to gateway (vnp_TxnRef / orderId)
    provider_transaction_id VARCHAR(150) UNIQUE,      -- gateway's id, known after callback
    provider_response_code VARCHAR(20),
    failure_reason VARCHAR(255),
    paid_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,                           -- payment URL validity
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_paid_at CHECK (
        (status IN ('succeeded', 'refund_required')) = (paid_at IS NOT NULL)
    ),
    CONSTRAINT chk_paid_has_txn CHECK (
        status NOT IN ('succeeded', 'refund_required') OR provider_transaction_id IS NOT NULL
    )
);
CREATE INDEX idx_payments_booking_created ON payments (booking_id, created_at DESC);
CREATE UNIQUE INDEX uq_one_successful_payment_per_booking ON payments (booking_id)
    WHERE status = 'succeeded';
CREATE INDEX idx_payments_refund_required ON payments (created_at)
    WHERE status = 'refund_required';

-- Payment amount must equal the booking total (pay-in-full MVP).
CREATE OR REPLACE FUNCTION payments_check_amount()
RETURNS TRIGGER AS $$
DECLARE
    v_total BIGINT;
BEGIN
    SELECT total_fee_vnd INTO v_total FROM bookings WHERE id = NEW.booking_id;
    IF NEW.amount_vnd <> v_total THEN
        RAISE EXCEPTION 'Payment amount % does not match booking total %', NEW.amount_vnd, v_total
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_payments_check_amount BEFORE INSERT OR UPDATE OF amount_vnd, booking_id
    ON payments FOR EACH ROW EXECUTE FUNCTION payments_check_amount();
CREATE TRIGGER trg_payments_updated_at BEFORE UPDATE ON payments
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 8. payment_events - raw IPN/webhook/return log (audit + idempotency)
--    Insert FIRST; if idempotency_key already exists, the event was processed.
-- =====================================================================
CREATE TABLE payment_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID REFERENCES payments(id) ON DELETE RESTRICT,  -- NULL if order id unknown
    provider VARCHAR(10) NOT NULL CHECK (provider IN ('vnpay', 'momo')),
    event_type VARCHAR(20) NOT NULL CHECK (event_type IN ('ipn', 'return', 'query')),
    idempotency_key VARCHAR(200) NOT NULL UNIQUE,  -- e.g. provider:txn_id:response_code
    signature_valid BOOLEAN NOT NULL,
    payload JSONB NOT NULL,
    processing_result VARCHAR(30),                 -- applied / ignored_duplicate / amount_mismatch ...
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);
CREATE INDEX idx_payment_events_payment ON payment_events (payment_id, received_at);

-- =====================================================================
-- 9. handover_reports - customer SELF-REPORT, ONE row per booking (1-1).
--    Row is INSERTed at pickup (pickup_* columns); the return_* columns are
--    filled ONCE by an UPDATE at return. Neither part can be overwritten.
-- =====================================================================
CREATE TABLE handover_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL UNIQUE REFERENCES bookings(id) ON DELETE RESTRICT,
    -- Pickup
    pickup_odometer_km INTEGER CHECK (pickup_odometer_km >= 0),
    pickup_fuel_percent SMALLINT CHECK (pickup_fuel_percent BETWEEN 0 AND 100),
    pickup_battery_percent SMALLINT CHECK (pickup_battery_percent BETWEEN 0 AND 100),
    pickup_photo_urls TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    pickup_notes VARCHAR(2000),
    pickup_reported_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Return (all NULL / empty until the customer returns the vehicle)
    return_odometer_km INTEGER CHECK (return_odometer_km >= 0),
    return_fuel_percent SMALLINT CHECK (return_fuel_percent BETWEEN 0 AND 100),
    return_battery_percent SMALLINT CHECK (return_battery_percent BETWEEN 0 AND 100),
    return_photo_urls TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    return_notes VARCHAR(2000),
    return_reported_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_handover_photo_count CHECK (
        cardinality(pickup_photo_urls) <= 10 AND cardinality(return_photo_urls) <= 10
    ),
    CONSTRAINT chk_handover_odometer CHECK (
        return_odometer_km IS NULL OR pickup_odometer_km IS NULL
        OR return_odometer_km >= pickup_odometer_km
    ),
    CONSTRAINT chk_handover_return_time CHECK (
        return_reported_at IS NULL OR return_reported_at >= pickup_reported_at
    ),
    -- Return data only exists together with return_reported_at.
    CONSTRAINT chk_handover_return_complete CHECK (
        return_reported_at IS NOT NULL OR (
            return_odometer_km IS NULL AND return_fuel_percent IS NULL
            AND return_battery_percent IS NULL AND return_notes IS NULL
            AND cardinality(return_photo_urls) = 0
        )
    )
);

-- INSERT = pickup report (booking confirmed/ongoing, no return data yet).
-- UPDATE = add return report once (booking ongoing/completed); pickup part frozen.
CREATE OR REPLACE FUNCTION handover_before_write()
RETURNS TRIGGER AS $$
DECLARE
    v_status VARCHAR(20);
BEGIN
    SELECT status INTO v_status FROM bookings WHERE id = NEW.booking_id;

    IF TG_OP = 'INSERT' THEN
        IF v_status NOT IN ('confirmed', 'ongoing') THEN
            RAISE EXCEPTION 'Cannot create pickup report for booking in status %', v_status
                USING ERRCODE = 'check_violation';
        END IF;
        IF NEW.return_reported_at IS NOT NULL THEN
            RAISE EXCEPTION 'Return part must be added later by UPDATE'
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;

    IF NEW.booking_id <> OLD.booking_id
       OR (NEW.pickup_odometer_km, NEW.pickup_fuel_percent, NEW.pickup_battery_percent,
           NEW.pickup_photo_urls, NEW.pickup_notes, NEW.pickup_reported_at)
          IS DISTINCT FROM
          (OLD.pickup_odometer_km, OLD.pickup_fuel_percent, OLD.pickup_battery_percent,
           OLD.pickup_photo_urls, OLD.pickup_notes, OLD.pickup_reported_at) THEN
        RAISE EXCEPTION 'Pickup report cannot be changed'
            USING ERRCODE = 'check_violation';
    END IF;

    IF (NEW.return_odometer_km, NEW.return_fuel_percent, NEW.return_battery_percent,
        NEW.return_photo_urls, NEW.return_notes, NEW.return_reported_at)
       IS DISTINCT FROM
       (OLD.return_odometer_km, OLD.return_fuel_percent, OLD.return_battery_percent,
        OLD.return_photo_urls, OLD.return_notes, OLD.return_reported_at) THEN
        IF OLD.return_reported_at IS NOT NULL THEN
            RAISE EXCEPTION 'Return report cannot be changed'
                USING ERRCODE = 'check_violation';
        END IF;
        IF v_status NOT IN ('ongoing', 'completed') THEN
            RAISE EXCEPTION 'Cannot add return report for booking in status %', v_status
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_handover_before_write BEFORE INSERT OR UPDATE ON handover_reports
    FOR EACH ROW EXECUTE FUNCTION handover_before_write();
CREATE TRIGGER trg_handover_updated_at BEFORE UPDATE ON handover_reports
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

-- =====================================================================
-- 10. reviews - one per completed booking
-- =====================================================================
CREATE TABLE reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL UNIQUE REFERENCES bookings(id) ON DELETE RESTRICT,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE OR REPLACE FUNCTION reviews_check_booking()
RETURNS TRIGGER AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM bookings WHERE id = NEW.booking_id AND status = 'completed') THEN
        RAISE EXCEPTION 'Only completed bookings can be reviewed'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_reviews_check_booking BEFORE INSERT ON reviews
    FOR EACH ROW EXECUTE FUNCTION reviews_check_booking();
CREATE TRIGGER trg_reviews_updated_at BEFORE UPDATE ON reviews
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

COMMIT;
