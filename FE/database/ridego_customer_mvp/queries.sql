-- RideGo Customer MVP sample SQL (for use as separate, parameterized queries).
-- Not intended to be run all at once through psql: $1, $2, ... are parameters.

-- A. Find vehicles available for a selected station and rental interval.
-- $1 station UUID; $2 start timestamptz; $3 end timestamptz.
-- Validate $3 > $2 in NestJS before querying.
SELECT v.id, v.license_plate, v.color,
       vm.id AS model_id, vm.brand, vm.model_name,
       vm.hourly_rate_vnd, vm.daily_rate_vnd
FROM vehicles v
JOIN vehicle_models vm ON vm.id = v.model_id
JOIN stations s ON s.id = v.station_id
WHERE s.id = $1::uuid
  AND s.is_active = TRUE
  AND vm.is_active = TRUE
  AND v.availability_status = 'ready'
  AND NOT EXISTS (
      SELECT 1 FROM bookings b
      WHERE b.vehicle_id = v.id
        AND b.status IN ('pending_payment', 'confirmed', 'ongoing', 'completed')
        AND tstzrange(b.start_at, b.end_at, '[)')
            && tstzrange($2::timestamptz, $3::timestamptz, '[)')
  )
  -- A currently ongoing rental may overrun its planned end time.
  AND NOT EXISTS (
      SELECT 1 FROM bookings b
      WHERE b.vehicle_id = v.id
        AND b.status = 'ongoing'
        AND b.actual_return_at IS NULL
  )
ORDER BY vm.brand, vm.model_name, v.license_plate;

-- B. Release unpaid reservations when their holds expire.
-- Run using a scheduled NestJS job; do it before availability checkout too.
UPDATE bookings
SET status = 'expired'
WHERE status = 'pending_payment'
  AND payment_deadline <= now()
RETURNING id, booking_code;

-- C. Show booking history of the authenticated customer.
-- $1 = authenticated customer UUID from validated access token.
SELECT b.id, b.booking_code, b.status, b.start_at, b.end_at,
       b.total_fee_vnd, s.name AS station_name,
       v.license_plate, vm.brand, vm.model_name
FROM bookings b
JOIN stations s ON s.id = b.station_id
JOIN vehicles v ON v.id = b.vehicle_id
JOIN vehicle_models vm ON vm.id = v.model_id
WHERE b.customer_id = $1::uuid
ORDER BY b.created_at DESC;

-- D. Catalog: models available in a station (NOT time-specific).
-- $1 = station UUID.
SELECT DISTINCT vm.id, vm.brand, vm.model_name, vm.vehicle_type,
       vm.hourly_rate_vnd, vm.daily_rate_vnd
FROM vehicle_models vm
JOIN vehicles v ON v.model_id = vm.id
JOIN stations s ON s.id = v.station_id
WHERE s.id = $1::uuid
  AND s.is_active AND vm.is_active
  AND v.availability_status = 'ready'
ORDER BY vm.brand, vm.model_name;
