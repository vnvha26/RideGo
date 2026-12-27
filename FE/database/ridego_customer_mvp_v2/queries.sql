-- RideGo Customer MVP v2 - sample parameterized SQL for NestJS repositories.
-- $1, $2, ... are bind parameters. Do NOT run this file as a whole in psql.
-- Buffer: bookings.buffer_minutes defaults to 30; queries below use the same value.

-- ---------------------------------------------------------------------
-- A. Vehicles free at a station for a requested interval.
-- $1 station UUID; $2 start_at; $3 end_at   (validate $3 > $2, $2 > now() in NestJS)
-- ---------------------------------------------------------------------
SELECT v.id, v.license_plate, v.color, v.battery_percent,
       vm.id AS model_id, vm.brand, vm.model_name, vm.vehicle_type,
       vm.hourly_rate_vnd, vm.daily_rate_vnd,
       img.images                      -- JSON array: this vehicle's own photos
FROM vehicles v
JOIN vehicle_models vm ON vm.id = v.model_id
JOIN stations s ON s.id = v.station_id
LEFT JOIN LATERAL (
    SELECT COALESCE(json_agg(vi.image_url ORDER BY vi.sort_order), '[]'::json) AS images
    FROM vehicle_images vi WHERE vi.vehicle_id = v.id
) img ON TRUE
WHERE s.id = $1::uuid
  AND s.is_active AND vm.is_active
  AND v.availability_status = 'ready'
  -- 1) No overlapping slot (same predicate as the EXCLUDE constraint).
  AND NOT EXISTS (
      SELECT 1 FROM bookings b
      WHERE b.vehicle_id = v.id
        AND b.status IN ('pending_payment', 'confirmed', 'ongoing', 'completed')
        AND tstzrange(b.start_at, b.blocked_until, '[)')
            && tstzrange($2::timestamptz, $3::timestamptz + interval '30 minutes', '[)')
  )
  -- 2) Overdue rental (past blocked_until, not returned): return time unknown,
  --    so hide the vehicle until it comes back. Normal ongoing rentals do NOT
  --    hide the vehicle for future dates any more.
  AND NOT EXISTS (
      SELECT 1 FROM bookings b
      WHERE b.vehicle_id = v.id
        AND b.status = 'ongoing'
        AND b.blocked_until < now()
  )
ORDER BY vm.brand, vm.model_name, v.license_plate;

-- ---------------------------------------------------------------------
-- B. Scheduled job (every minute): expire unpaid holds.
-- ---------------------------------------------------------------------
UPDATE bookings
SET status = 'expired'
WHERE status = 'pending_payment'
  AND payment_deadline <= now()
RETURNING id, booking_code;

-- ---------------------------------------------------------------------
-- C. Create booking (one transaction). Price computed by NestJS from vehicle_models.
-- ---------------------------------------------------------------------
-- C1. Expire stale holds of this customer and this vehicle first, so a dead hold
--     does not block the new insert.
UPDATE bookings
SET status = 'expired'
WHERE status = 'pending_payment'
  AND payment_deadline <= now()
  AND (customer_id = $1::uuid OR vehicle_id = $2::uuid);

-- C2. Insert. Errors to map in NestJS:
--   23P01 exclusion_violation (ex_booking_no_overlapping_vehicle) -> 409 "Xe vừa được đặt"
--   23505 unique_violation (uq_one_pending_booking_per_customer)  -> 409 "Bạn còn đơn chưa thanh toán"
--   23514 check_violation (wrong station, ...)                    -> 400
-- $1 customer; $2 vehicle; $3 station; $4 start; $5 end; $6 rate_unit;
-- $7 billable_units; $8 unit_rate_vnd; $9 booking_code
INSERT INTO bookings (customer_id, vehicle_id, station_id, start_at, end_at,
                      rate_unit, billable_units, unit_rate_vnd,
                      booking_code, payment_deadline)
VALUES ($1::uuid, $2::uuid, $3::uuid, $4::timestamptz, $5::timestamptz,
        $6, $7, $8, $9, now() + interval '15 minutes')
RETURNING id, booking_code, total_fee_vnd, payment_deadline;

-- ---------------------------------------------------------------------
-- D. Create payment attempt. Amount must equal total_fee_vnd (trigger checks).
-- $1 booking id; $2 customer id (ownership); $3 method; $4 provider_order_id
-- ---------------------------------------------------------------------
INSERT INTO payments (booking_id, method, amount_vnd, provider_order_id, expires_at)
SELECT b.id, $3, b.total_fee_vnd, $4, b.payment_deadline
FROM bookings b
WHERE b.id = $1::uuid
  AND b.customer_id = $2::uuid
  AND b.status = 'pending_payment'
  AND b.payment_deadline > now()
RETURNING id, amount_vnd, provider_order_id;

-- ---------------------------------------------------------------------
-- E. Process IPN/webhook (one transaction, after verifying the signature).
-- ---------------------------------------------------------------------
-- E1. Log event; ON CONFLICT means already processed -> return OK to gateway, stop.
INSERT INTO payment_events (payment_id, provider, event_type, idempotency_key,
                            signature_valid, payload)
SELECT p.id, $1, 'ipn', $2, $3, $4::jsonb
FROM (SELECT 1) x
LEFT JOIN payments p ON p.provider_order_id = $5
ON CONFLICT (idempotency_key) DO NOTHING
RETURNING id;

-- E2. Lock payment + booking.
SELECT p.id AS payment_id, p.status AS payment_status, p.amount_vnd,
       b.id AS booking_id, b.status AS booking_status, b.payment_deadline
FROM payments p
JOIN bookings b ON b.id = p.booking_id
WHERE p.provider_order_id = $1
FOR UPDATE OF p, b;

-- E3a. Success + booking still pending and not past deadline -> confirm both.
UPDATE payments
SET status = 'succeeded', provider_transaction_id = $2, provider_response_code = $3,
    paid_at = now()
WHERE id = $1::uuid AND status = 'pending';

UPDATE bookings
SET status = 'confirmed'            -- confirmed_at filled by trigger
WHERE id = $1::uuid AND status = 'pending_payment' AND payment_deadline > now();

-- E3b. Success but booking already expired/cancelled -> flag for manual refund.
UPDATE payments
SET status = 'refund_required', provider_transaction_id = $2,
    provider_response_code = $3, paid_at = now(),
    failure_reason = 'Paid after booking was no longer pending'
WHERE id = $1::uuid AND status = 'pending';

-- E3c. Gateway reported failure.
UPDATE payments
SET status = 'failed', provider_response_code = $2, failure_reason = $3
WHERE id = $1::uuid AND status = 'pending';

-- E4. Mark the event processed.
UPDATE payment_events SET processed_at = now(), processing_result = $2 WHERE id = $1::uuid;

-- ---------------------------------------------------------------------
-- F. Customer cancels. MVP has no refunds -> only unpaid bookings can be cancelled.
-- $1 booking; $2 customer; $3 reason
-- ---------------------------------------------------------------------
UPDATE bookings
SET status = 'cancelled', cancel_reason = $3
WHERE id = $1::uuid AND customer_id = $2::uuid AND status = 'pending_payment'
RETURNING id;

-- ---------------------------------------------------------------------
-- G. Pickup / return (customer self-service).
-- ---------------------------------------------------------------------
-- G1. Pickup: allowed from 15 minutes before start_at.
UPDATE bookings
SET status = 'ongoing', actual_pickup_at = now()
WHERE id = $1::uuid AND customer_id = $2::uuid AND status = 'confirmed'
  AND now() >= start_at - interval '15 minutes'
RETURNING id;

-- G2. Return.
UPDATE bookings
SET status = 'completed', actual_return_at = now()
WHERE id = $1::uuid AND customer_id = $2::uuid AND status = 'ongoing'
RETURNING id, (now() > end_at) AS returned_late;

-- G3. Pickup self-report (creates the single handover row).
-- $1 booking; $2 customer; $3 odometer; $4 fuel %; $5 battery %; $6 photo urls text[]; $7 notes
INSERT INTO handover_reports (booking_id, pickup_odometer_km, pickup_fuel_percent,
                              pickup_battery_percent, pickup_photo_urls, pickup_notes)
SELECT b.id, $3, $4, $5, $6::text[], $7
FROM bookings b
WHERE b.id = $1::uuid AND b.customer_id = $2::uuid
RETURNING id;

-- G4. Return self-report (fills the return part of the same row, only once).
-- $1 booking; $2 customer; $3 odometer; $4 fuel %; $5 battery %; $6 photo urls text[]; $7 notes
UPDATE handover_reports h
SET return_odometer_km = $3, return_fuel_percent = $4, return_battery_percent = $5,
    return_photo_urls = $6::text[], return_notes = $7, return_reported_at = now()
FROM bookings b
WHERE h.booking_id = b.id AND b.id = $1::uuid AND b.customer_id = $2::uuid
  AND h.return_reported_at IS NULL
RETURNING h.id, h.return_odometer_km - h.pickup_odometer_km AS km_driven;

-- ---------------------------------------------------------------------
-- H. Booking history of the authenticated customer.
-- $1 customer UUID from the validated access token; $2 limit; $3 offset
-- ---------------------------------------------------------------------
SELECT b.id, b.booking_code, b.status, b.start_at, b.end_at,
       b.total_fee_vnd, b.payment_deadline,
       s.name AS station_name, v.license_plate, vm.brand, vm.model_name,
       (r.id IS NOT NULL) AS has_review
FROM bookings b
JOIN stations s ON s.id = b.station_id
JOIN vehicles v ON v.id = b.vehicle_id
JOIN vehicle_models vm ON vm.id = v.model_id
LEFT JOIN reviews r ON r.booking_id = b.id
WHERE b.customer_id = $1::uuid
ORDER BY b.created_at DESC
LIMIT $2 OFFSET $3;

-- ---------------------------------------------------------------------
-- I. Vehicles at a station (not time-specific), each with ITS OWN photos
--    and the rating of its model.
-- $1 station UUID
-- ---------------------------------------------------------------------
SELECT v.id, v.license_plate, v.color, v.battery_percent,
       vm.brand, vm.model_name, vm.vehicle_type,
       vm.hourly_rate_vnd, vm.daily_rate_vnd,
       img.images, rt.avg_rating, rt.review_count
FROM vehicles v
JOIN vehicle_models vm ON vm.id = v.model_id
JOIN stations s ON s.id = v.station_id
LEFT JOIN LATERAL (
    SELECT COALESCE(json_agg(vi.image_url ORDER BY vi.sort_order), '[]'::json) AS images
    FROM vehicle_images vi WHERE vi.vehicle_id = v.id
) img ON TRUE
LEFT JOIN LATERAL (
    SELECT round(avg(r.rating), 1) AS avg_rating, count(*) AS review_count
    FROM reviews r
    JOIN bookings b ON b.id = r.booking_id
    JOIN vehicles v2 ON v2.id = b.vehicle_id
    WHERE v2.model_id = v.model_id
) rt ON TRUE
WHERE s.id = $1::uuid
  AND s.is_active AND vm.is_active
  AND v.availability_status = 'ready'
ORDER BY vm.brand, vm.model_name, v.license_plate;

-- ---------------------------------------------------------------------
-- I2. Vehicle detail screen: one vehicle + all of its photos.
-- $1 vehicle UUID
-- ---------------------------------------------------------------------
SELECT v.id, v.license_plate, v.color, v.model_year, v.battery_percent,
       v.availability_status,
       vm.brand, vm.model_name, vm.vehicle_type, vm.description, vm.seats,
       vm.hourly_rate_vnd, vm.daily_rate_vnd,
       s.id AS station_id, s.name AS station_name, s.address,
       img.images
FROM vehicles v
JOIN vehicle_models vm ON vm.id = v.model_id
JOIN stations s ON s.id = v.station_id
LEFT JOIN LATERAL (
    SELECT COALESCE(json_agg(json_build_object('id', vi.id, 'url', vi.image_url)
                             ORDER BY vi.sort_order), '[]'::json) AS images
    FROM vehicle_images vi WHERE vi.vehicle_id = v.id
) img ON TRUE
WHERE v.id = $1::uuid;

-- ---------------------------------------------------------------------
-- J. Payments needing manual refund (for the developer / future admin).
-- ---------------------------------------------------------------------
SELECT p.id, p.provider_order_id, p.provider_transaction_id, p.amount_vnd, p.paid_at,
       b.booking_code, b.status AS booking_status, u.email
FROM payments p
JOIN bookings b ON b.id = p.booking_id
JOIN users u ON u.id = b.customer_id
WHERE p.status = 'refund_required'
ORDER BY p.paid_at;
