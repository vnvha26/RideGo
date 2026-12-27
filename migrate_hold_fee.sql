-- Bỏ phí mở khóa, thay bằng phí giữ xe (chỉ tính khi chuyến đi bắt đầu từ một lượt đặt trước).
-- Dành cho database đang có dữ liệu. Chạy lại nhiều lần không sao.
-- Các chuyến cũ giữ nguyên số tiền đã tính.
SET client_encoding = 'UTF8';

BEGIN;

DO $mig$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'vehicle_models' AND column_name = 'unlock_fee_vnd') THEN
        ALTER TABLE vehicle_models RENAME COLUMN unlock_fee_vnd TO hold_fee_vnd;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'trips' AND column_name = 'unlock_fee_vnd') THEN
        ALTER TABLE trips RENAME COLUMN unlock_fee_vnd TO hold_fee_vnd;
    END IF;
END
$mig$;

-- Trigger của bảng trips có nhắc tên cột cũ nên phải tạo lại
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

COMMIT;
