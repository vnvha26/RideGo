-- RideGo Customer MVP - PostgreSQL 16+
-- Fresh database only. All money values are integer VND (BIGINT).
-- Run schema.sql first, then seed.sql.
-- No staff, admin, maintenance, refunds, or deposit collection in this version.

BEGIN;
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- 1. Customer accounts. No role: every account is a customer in this MVP.
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email TEXT NOT NULL,
    phone VARCHAR(20) UNIQUE,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    account_status VARCHAR(12) NOT NULL DEFAULT 'active'
        CHECK (account_status IN ('active', 'locked')),
    email_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_user_email_not_blank CHECK (length(btrim(email)) > 3),
    CONSTRAINT chk_user_name_not_blank CHECK (length(btrim(full_name)) > 0)
);
CREATE UNIQUE INDEX uq_users_email_normalized ON users (lower(btrim(email)));

-- 2. Rental stations. MVP: customer picks up and returns at one station.
CREATE TABLE stations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    address TEXT NOT NULL,
    latitude NUMERIC(9,6),
    longitude NUMERIC(9,6),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_station_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_station_lng CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_station_pair_coords CHECK ((latitude IS NULL) = (longitude IS NULL))
);

-- 3. Vehicle catalog. One model can represent many physical vehicles.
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
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 4. Individual units, each with its own license plate and booking calendar.
CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_id UUID NOT NULL REFERENCES vehicle_models(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    license_plate VARCHAR(30) NOT NULL UNIQUE,
    color VARCHAR(50),
    model_year SMALLINT CHECK (model_year BETWEEN 1990 AND 2100),
    battery_percent SMALLINT CHECK (battery_percent BETWEEN 0 AND 100),
    availability_status VARCHAR(15) NOT NULL DEFAULT 'ready'
        CHECK (availability_status IN ('ready', 'unavailable')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_vehicles_station_status ON vehicles (station_id, availability_status);
CREATE INDEX idx_vehicles_model ON vehicles (model_id);

-- 5. Model image references (public or signed URLs supplied by backend).
CREATE TABLE vehicle_model_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_id UUID NOT NULL REFERENCES vehicle_models(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    sort_order SMALLINT NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    UNIQUE (model_id, sort_order)
);

-- 6. A booking reserves ONE physical vehicle over [start_at, end_at).
-- Pricing is snapped when booking is created; a later catalog price edit
-- never changes the historical booking price.
CREATE TABLE bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_code VARCHAR(35) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id) ON DELETE RESTRICT,
    station_id UUID NOT NULL REFERENCES stations(id) ON DELETE RESTRICT,
    start_at TIMESTAMPTZ NOT NULL,
    end_at TIMESTAMPTZ NOT NULL,
    actual_pickup_at TIMESTAMPTZ,
    actual_return_at TIMESTAMPTZ,
    rate_unit VARCHAR(10) NOT NULL CHECK (rate_unit IN ('hour', 'day')),
    billable_units INTEGER NOT NULL CHECK (billable_units >= 1),
    unit_rate_vnd BIGINT NOT NULL CHECK (unit_rate_vnd > 0),
    total_fee_vnd BIGINT GENERATED ALWAYS AS
        (billable_units * unit_rate_vnd) STORED,
    status VARCHAR(20) NOT NULL DEFAULT 'pending_payment'
        CHECK (status IN ('pending_payment', 'confirmed', 'ongoing',
                          'completed', 'cancelled', 'expired')),
    payment_deadline TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_booking_times CHECK (end_at > start_at),
    CONSTRAINT chk_actual_times CHECK (
        actual_return_at IS NULL OR actual_pickup_at IS NULL
        OR actual_return_at >= actual_pickup_at
    ),
    CONSTRAINT chk_pending_deadline CHECK (
        status <> 'pending_payment' OR payment_deadline IS NOT NULL
    )
);

-- Avoid double booking even if two customers race to reserve the same vehicle.
-- The constraint still blocks slots from completed bookings for their scheduled
-- time; terminal cancelled/expired bookings release the reserved slot.
ALTER TABLE bookings ADD CONSTRAINT ex_booking_no_overlapping_vehicle
    EXCLUDE USING gist (
        vehicle_id WITH =,
        tstzrange(start_at, end_at, '[)') WITH &&
    )
    WHERE (status IN ('pending_payment', 'confirmed', 'ongoing', 'completed'));

CREATE INDEX idx_booking_customer_created ON bookings (customer_id, created_at DESC);
CREATE INDEX idx_booking_vehicle_start ON bookings (vehicle_id, start_at);
CREATE INDEX idx_booking_payment_deadline ON bookings (payment_deadline)
    WHERE status = 'pending_payment';
CREATE INDEX idx_booking_status_start ON bookings (status, start_at);

-- 7. Payment gateway attempts; ONE booking may have MULTIPLE attempts.
-- MVP uses online methods because cash reconciliation would require staff.
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE RESTRICT,
    method VARCHAR(10) NOT NULL CHECK (method IN ('vnpay', 'momo')),
    amount_vnd BIGINT NOT NULL CHECK (amount_vnd > 0),
    status VARCHAR(12) NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'succeeded', 'failed', 'cancelled')),
    provider_order_id VARCHAR(150) UNIQUE,
    provider_transaction_id VARCHAR(150) UNIQUE,
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_paid_at CHECK (status <> 'succeeded' OR paid_at IS NOT NULL)
);
CREATE INDEX idx_payments_booking_created ON payments (booking_id, created_at DESC);
-- Ensure at most one successful payment per booking for the MVP's pay-in-full flow.
CREATE UNIQUE INDEX uq_one_successful_payment_per_booking ON payments (booking_id)
    WHERE status = 'succeeded';

-- 8. Optional customer self-report at pickup and return.
-- This is SELF-REPORTED data; it is not staff verification.
CREATE TABLE handover_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE RESTRICT,
    stage VARCHAR(10) NOT NULL CHECK (stage IN ('pickup', 'return')),
    odometer_km INTEGER CHECK (odometer_km >= 0),
    fuel_percent SMALLINT CHECK (fuel_percent BETWEEN 0 AND 100),
    battery_percent SMALLINT CHECK (battery_percent BETWEEN 0 AND 100),
    photo_urls TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (booking_id, stage)
);

-- 9. One rating per completed booking; enforce ownership/status in NestJS.
CREATE TABLE reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id UUID NOT NULL UNIQUE REFERENCES bookings(id) ON DELETE RESTRICT,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Automatic updated_at for ordinary updates.
CREATE OR REPLACE FUNCTION touch_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER trg_stations_updated_at BEFORE UPDATE ON stations
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER trg_vehicle_models_updated_at BEFORE UPDATE ON vehicle_models
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER trg_vehicles_updated_at BEFORE UPDATE ON vehicles
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER trg_bookings_updated_at BEFORE UPDATE ON bookings
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
CREATE TRIGGER trg_payments_updated_at BEFORE UPDATE ON payments
    FOR EACH ROW EXECUTE FUNCTION touch_updated_at();

COMMIT;
