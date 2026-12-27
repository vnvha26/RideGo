-- =====================================================================
-- RideGo Simple Database Schema (Tables & Foreign Keys only)
-- =====================================================================

-- 1. users
CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    phone VARCHAR(20) UNIQUE,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    account_status VARCHAR(12) NOT NULL DEFAULT 'active',
    reserve_blocked_until TIMESTAMPTZ,
    email_verified_at TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 2. stations
CREATE TABLE stations (
    id UUID PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    address TEXT NOT NULL,
    latitude NUMERIC(9,6) NOT NULL,
    longitude NUMERIC(9,6) NOT NULL,
    phone VARCHAR(20),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 3. vehicle_models
CREATE TABLE vehicle_models (
    id UUID PRIMARY KEY,
    brand VARCHAR(100) NOT NULL,
    model_name VARCHAR(150) NOT NULL,
    vehicle_type VARCHAR(25) NOT NULL,
    description TEXT,
    image_url TEXT,
    max_range_km SMALLINT,
    max_speed_kmh SMALLINT,
    hold_fee_vnd BIGINT NOT NULL DEFAULT 0,
    rate_per_unit_vnd BIGINT NOT NULL,
    billing_unit_minutes SMALLINT NOT NULL DEFAULT 15,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 4. vehicles
CREATE TABLE vehicles (
    id UUID PRIMARY KEY,
    model_id UUID NOT NULL REFERENCES vehicle_models(id),
    station_id UUID NOT NULL REFERENCES stations(id),
    vehicle_code VARCHAR(30) NOT NULL UNIQUE,
    qr_code VARCHAR(100) NOT NULL UNIQUE,
    license_plate VARCHAR(30) UNIQUE,
    color VARCHAR(50),
    model_year SMALLINT,
    battery_percent SMALLINT,
    availability_status VARCHAR(15) NOT NULL DEFAULT 'ready',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 5. reservations
CREATE TABLE reservations (
    id UUID PRIMARY KEY,
    reservation_code VARCHAR(35) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    station_id UUID NOT NULL REFERENCES stations(id),
    hold_minutes SMALLINT NOT NULL DEFAULT 10,
    hold_fee_vnd BIGINT NOT NULL DEFAULT 0,
    status VARCHAR(15) NOT NULL DEFAULT 'active',
    expires_at TIMESTAMPTZ NOT NULL,
    converted_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    expired_at TIMESTAMPTZ,
    cancel_reason VARCHAR(255),
    cancelled_by_system BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 6. trips
CREATE TABLE trips (
    id UUID PRIMARY KEY,
    trip_code VARCHAR(35) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    reservation_id UUID UNIQUE REFERENCES reservations(id),
    pickup_station_id UUID NOT NULL REFERENCES stations(id),
    return_station_id UUID REFERENCES stations(id),
    started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at TIMESTAMPTZ,
    duration_minutes INTEGER,
    pickup_battery_percent SMALLINT,
    return_battery_percent SMALLINT,
    distance_meters INTEGER,
    route JSONB,
    hold_fee_vnd BIGINT NOT NULL DEFAULT 0,
    rate_per_unit_vnd BIGINT NOT NULL,
    billing_unit_minutes SMALLINT NOT NULL DEFAULT 15,
    billable_units INTEGER,
    surcharge_vnd BIGINT NOT NULL DEFAULT 0,
    total_fee_vnd BIGINT,
    status VARCHAR(15) NOT NULL DEFAULT 'ongoing',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 7. payments
CREATE TABLE payments (
    id UUID PRIMARY KEY,
    trip_id UUID REFERENCES trips(id),
    reservation_id UUID REFERENCES reservations(id),
    method VARCHAR(10) NOT NULL,
    amount_vnd BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    provider_order_id VARCHAR(150) NOT NULL UNIQUE,
    provider_transaction_id VARCHAR(150),
    provider_response_code VARCHAR(20),
    failure_reason VARCHAR(255),
    paid_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 8. payment_events
CREATE TABLE payment_events (
    id UUID PRIMARY KEY,
    payment_id UUID REFERENCES payments(id),
    provider VARCHAR(10) NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL UNIQUE,
    signature_valid BOOLEAN NOT NULL,
    payload JSONB NOT NULL,
    processing_result VARCHAR(30),
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);

-- 9. reviews
CREATE TABLE reviews (
    id UUID PRIMARY KEY,
    trip_id UUID NOT NULL UNIQUE REFERENCES trips(id),
    rating SMALLINT NOT NULL,
    comment VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
