-- Khách đang giữ mà xe chuyển bảo trì: tự hủy lượt giữ, miễn phí, không tính vào số lần hủy.
-- Dành cho database đang có dữ liệu, chạy SAU migrate_hold_fee_charge.sql. Chạy lại nhiều lần không sao.
SET client_encoding = 'UTF8';

BEGIN;

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS cancelled_by_system BOOLEAN NOT NULL DEFAULT FALSE;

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

DROP TRIGGER IF EXISTS trg_reservations_after_abandon ON reservations;
CREATE TRIGGER trg_reservations_after_abandon AFTER UPDATE OF status ON reservations
    FOR EACH ROW
    WHEN (OLD.status = 'active' AND NEW.status IN ('cancelled', 'expired') AND NOT NEW.cancelled_by_system)
    EXECUTE FUNCTION reservations_after_abandon();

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

DROP TRIGGER IF EXISTS trg_vehicles_release_hold ON vehicles;
CREATE TRIGGER trg_vehicles_release_hold AFTER UPDATE OF availability_status ON vehicles
    FOR EACH ROW
    WHEN (OLD.availability_status = 'ready' AND NEW.availability_status <> 'ready')
    EXECUTE FUNCTION vehicles_release_hold();

COMMIT;
