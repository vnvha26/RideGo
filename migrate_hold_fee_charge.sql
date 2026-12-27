-- Xác nhận giữ xe là tính phí, kể cả khi sau đó hủy hoặc để hết giờ.
-- Dành cho database đang có dữ liệu, chạy SAU migrate_hold_fee.sql. Chạy lại nhiều lần không sao.
-- Các lượt giữ xe cũ giữ nguyên phí 0đ, không bị tính nợ.
SET client_encoding = 'UTF8';

BEGIN;

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS hold_fee_vnd BIGINT NOT NULL DEFAULT 0 CHECK (hold_fee_vnd >= 0);

ALTER TABLE payments ALTER COLUMN trip_id DROP NOT NULL;
ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS reservation_id UUID REFERENCES reservations(id) ON DELETE RESTRICT;
ALTER TABLE payments DROP CONSTRAINT IF EXISTS chk_payment_target;
ALTER TABLE payments
    ADD CONSTRAINT chk_payment_target CHECK (num_nonnulls(trip_id, reservation_id) = 1);
CREATE UNIQUE INDEX IF NOT EXISTS uq_one_successful_payment_per_reservation ON payments (reservation_id)
    WHERE status = 'succeeded';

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
       OR NEW.hold_minutes <> OLD.hold_minutes OR NEW.hold_fee_vnd <> OLD.hold_fee_vnd OR NEW.expires_at <> OLD.expires_at THEN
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

DROP TRIGGER IF EXISTS trg_payments_check_trip ON payments;
CREATE TRIGGER trg_payments_check_trip BEFORE INSERT OR UPDATE OF amount_vnd, trip_id, reservation_id
    ON payments FOR EACH ROW EXECUTE FUNCTION payments_check_trip();

COMMIT;
