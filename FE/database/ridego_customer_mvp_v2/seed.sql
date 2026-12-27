-- RideGo Customer MVP v2 - demo seed. Stations, plates and people are NOT real.
-- Demo login for both users: password = Demo@123 (bcrypt, cost 10)
-- Bookings go through the real status flow because the trigger only allows
-- INSERT as pending_payment.
BEGIN;

INSERT INTO users (id, email, phone, password_hash, full_name, email_verified_at) VALUES
 ('40000000-0000-4000-8000-000000000001', 'an.demo@ridego.test', '+84900000001',
  '$2b$10$TGPT2m2pMH4RRY2b2uf7Sed1bTlZM/yrLRJlo29a3SNZ3EDbD4VrW', 'Nguyễn Văn An', now()),
 ('40000000-0000-4000-8000-000000000002', 'binh.demo@ridego.test', '+84900000002',
  '$2b$10$TGPT2m2pMH4RRY2b2uf7Sed1bTlZM/yrLRJlo29a3SNZ3EDbD4VrW', 'Trần Thị Bình', NULL);

INSERT INTO stations (id, code, name, address, latitude, longitude, open_time, close_time) VALUES
 ('10000000-0000-4000-8000-000000000001', 'RG-HN-01', 'RideGo Station A', 'Sample address A, Hà Nội',
  21.005000, 105.843000, '06:00', '22:00'),
 ('10000000-0000-4000-8000-000000000002', 'RG-HN-02', 'RideGo Station B', 'Sample address B, Hà Nội',
  21.028000, 105.852000, NULL, NULL);   -- 24/7

INSERT INTO vehicle_models
    (id, brand, model_name, vehicle_type, description, hourly_rate_vnd, daily_rate_vnd) VALUES
 ('20000000-0000-4000-8000-000000000001', 'Honda', 'Vision Demo', 'scooter',
  'Demo gasoline scooter', 25000, 140000),
 ('20000000-0000-4000-8000-000000000002', 'VinFast', 'E-Scooter Demo', 'electric_bike',
  'Demo electric scooter', 20000, 120000);

INSERT INTO vehicles (id, model_id, station_id, license_plate, color, battery_percent) VALUES
 ('30000000-0000-4000-8000-000000000001', '20000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000001', 'DEMO-HN-001', 'White', NULL),
 ('30000000-0000-4000-8000-000000000002', '20000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000001', 'DEMO-HN-002', 'Black', NULL),
 ('30000000-0000-4000-8000-000000000003', '20000000-0000-4000-8000-000000000002',
  '10000000-0000-4000-8000-000000000002', 'DEMO-HN-003', 'Green', 90);

-- Each vehicle has its OWN photos (white bike -> white photos, etc.)
INSERT INTO vehicle_images (vehicle_id, image_url, sort_order) VALUES
 ('30000000-0000-4000-8000-000000000001', 'https://example.com/img/DEMO-HN-001-front.jpg', 0),
 ('30000000-0000-4000-8000-000000000001', 'https://example.com/img/DEMO-HN-001-side.jpg', 1),
 ('30000000-0000-4000-8000-000000000002', 'https://example.com/img/DEMO-HN-002-front.jpg', 0),
 ('30000000-0000-4000-8000-000000000002', 'https://example.com/img/DEMO-HN-002-side.jpg', 1),
 ('30000000-0000-4000-8000-000000000003', 'https://example.com/img/DEMO-HN-003-front.jpg', 0);

-- Booking 1: completed last week (An, DEMO-HN-001, 4 hours) + payment + reports + review
INSERT INTO bookings (id, booking_code, customer_id, vehicle_id, station_id, start_at, end_at,
                      rate_unit, billable_units, unit_rate_vnd, payment_deadline) VALUES
 ('50000000-0000-4000-8000-000000000001', 'RG-DEMO-0001',
  '40000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000001',
  date_trunc('hour', now()) - interval '7 days',
  date_trunc('hour', now()) - interval '7 days' + interval '4 hours',
  'hour', 4, 25000, now() + interval '15 minutes');

INSERT INTO payments (id, booking_id, method, amount_vnd, provider_order_id) VALUES
 ('60000000-0000-4000-8000-000000000001', '50000000-0000-4000-8000-000000000001',
  'vnpay', 100000, 'VNP-DEMO-0001');
UPDATE payments SET status = 'succeeded', provider_transaction_id = 'VNPTXN-DEMO-0001',
       provider_response_code = '00', paid_at = now()
 WHERE id = '60000000-0000-4000-8000-000000000001';
UPDATE bookings SET status = 'confirmed' WHERE id = '50000000-0000-4000-8000-000000000001';
UPDATE bookings SET status = 'ongoing', actual_pickup_at = start_at
 WHERE id = '50000000-0000-4000-8000-000000000001';
INSERT INTO handover_reports (booking_id, pickup_odometer_km, pickup_fuel_percent,
                              pickup_photo_urls, pickup_notes) VALUES
 ('50000000-0000-4000-8000-000000000001', 12030, 80,
  ARRAY['https://example.com/handover/RG-DEMO-0001-pickup-1.jpg'], 'Xe sạch, không trầy');
UPDATE bookings SET status = 'completed', actual_return_at = end_at - interval '10 minutes'
 WHERE id = '50000000-0000-4000-8000-000000000001';
UPDATE handover_reports
SET return_odometer_km = 12072, return_fuel_percent = 55,
    return_photo_urls = ARRAY['https://example.com/handover/RG-DEMO-0001-return-1.jpg'],
    return_reported_at = now()
WHERE booking_id = '50000000-0000-4000-8000-000000000001';
INSERT INTO reviews (booking_id, rating, comment) VALUES
 ('50000000-0000-4000-8000-000000000001', 5, 'Xe chạy êm, nhận xe nhanh');

-- Booking 2: confirmed, upcoming (Bình, DEMO-HN-003, 1 day)
INSERT INTO bookings (id, booking_code, customer_id, vehicle_id, station_id, start_at, end_at,
                      rate_unit, billable_units, unit_rate_vnd, payment_deadline) VALUES
 ('50000000-0000-4000-8000-000000000002', 'RG-DEMO-0002',
  '40000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000003',
  '10000000-0000-4000-8000-000000000002',
  date_trunc('day', now()) + interval '1 day 8 hours',
  date_trunc('day', now()) + interval '2 days 8 hours',
  'day', 1, 120000, now() + interval '15 minutes');
INSERT INTO payments (id, booking_id, method, amount_vnd, provider_order_id) VALUES
 ('60000000-0000-4000-8000-000000000002', '50000000-0000-4000-8000-000000000002',
  'momo', 120000, 'MOMO-DEMO-0002');
UPDATE payments SET status = 'succeeded', provider_transaction_id = 'MOMOTXN-DEMO-0002',
       provider_response_code = '0', paid_at = now()
 WHERE id = '60000000-0000-4000-8000-000000000002';
UPDATE bookings SET status = 'confirmed' WHERE id = '50000000-0000-4000-8000-000000000002';

-- Booking 3: pending payment, hold for 15 minutes (An, DEMO-HN-002, 2 hours, 3 days ahead)
INSERT INTO bookings (id, booking_code, customer_id, vehicle_id, station_id, start_at, end_at,
                      rate_unit, billable_units, unit_rate_vnd, payment_deadline) VALUES
 ('50000000-0000-4000-8000-000000000003', 'RG-DEMO-0003',
  '40000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002',
  '10000000-0000-4000-8000-000000000001',
  date_trunc('day', now()) + interval '3 days 9 hours',
  date_trunc('day', now()) + interval '3 days 11 hours',
  'hour', 2, 25000, now() + interval '15 minutes');
INSERT INTO payments (booking_id, method, amount_vnd, provider_order_id) VALUES
 ('50000000-0000-4000-8000-000000000003', 'vnpay', 50000, 'VNP-DEMO-0003');

COMMIT;
