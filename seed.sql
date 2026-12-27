
-- Demo login for both users: password = Demo@123

BEGIN;

-- 1. Users
INSERT INTO users (id, email, phone, password_hash, full_name, email_verified_at) VALUES
 ('40000000-0000-4000-8000-000000000001', 'an.demo@ridego.test', '+84900000001',
  '$2b$10$TGPT2m2pMH4RRY2b2uf7Sed1bTlZM/yrLRJlo29a3SNZ3EDbD4VrW', 'Nguyễn Văn An', now()),
 ('40000000-0000-4000-8000-000000000002', 'binh.demo@ridego.test', '+84900000002',
  '$2b$10$TGPT2m2pMH4RRY2b2uf7Sed1bTlZM/yrLRJlo29a3SNZ3EDbD4VrW', 'Trần Thị Bình', now());

-- 2. Stations (Quanh Đại học Bách khoa Hà Nội - HUST)
INSERT INTO stations (id, code, name, address, latitude, longitude, phone) VALUES
 ('10000000-0000-4000-8000-000000000001', 'ST-B1', 'Trạm Tòa B1 - HUST', 'Số 1 Đại Cồ Việt, Phường Bách Khoa, Hà Nội',
  21.004400, 105.846500, '+84240000001'),
 ('10000000-0000-4000-8000-000000000002', 'ST-PRB', 'Trạm Cổng Parabol', 'Số 1 Giải Phóng, Phường Bách Khoa, Hà Nội',
  21.005200, 105.841500, '+84240000002'),
 ('10000000-0000-4000-8000-000000000003', 'ST-TQB', 'Trạm Thư viện Tạ Quang Bửu', 'Số 15 Tạ Quang Bửu, Phường Bách Khoa, Hà Nội',
  21.004100, 105.844200, '+84240000003'),
 ('10000000-0000-4000-8000-000000000004', 'ST-KTX', 'Trạm KTX Bách khoa', 'Số 20 Trần Đại Nghĩa, Phường Bách Khoa, Hà Nội',
  21.001800, 105.847300, '+84240000004');

-- 3. Vehicle Models
INSERT INTO vehicle_models
    (id, brand, model_name, vehicle_type, description, image_url, max_range_km, max_speed_kmh,
     hold_fee_vnd, rate_per_unit_vnd, billing_unit_minutes) VALUES
 ('20000000-0000-4000-8000-000000000001', 'EcoRide', 'S1', 'electric_motorbike',
  'Xe máy điện nhỏ gọn, phù hợp di chuyển nội đô.',
  'https://example.com/ridego/models/ecoride-s1.jpg', 60, 45, 5000, 8000, 15),
 ('20000000-0000-4000-8000-000000000002', 'EcoRide', 'S3', 'electric_motorbike',
  'Xe máy điện pin lớn, vận hành êm ái.',
  'https://example.com/ridego/models/ecoride-s3.jpg', 70, 50, 5000, 8000, 15),
 ('20000000-0000-4000-8000-000000000003', 'EcoBike', 'C2', 'electric_bike',
  'Xe đạp trợ lực điện nhẹ, dễ điều khiển.',
  'https://example.com/ridego/models/ecobike-c2.jpg', 50, 30, 5000, 5000, 15);

-- 4. Vehicles (10 physical units)
INSERT INTO vehicles
    (id, model_id, station_id, vehicle_code, qr_code, license_plate, color, model_year, battery_percent) VALUES
 -- Trạm Tòa B1 - HUST
 ('30000000-0000-4000-8000-000000000001', '20000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000001', 'EV-0012', 'RIDEGO-QR-EV-0012', '29MĐ-00012', 'Xanh ngọc', 2025, 86),
 ('30000000-0000-4000-8000-000000000002', '20000000-0000-4000-8000-000000000003',
  '10000000-0000-4000-8000-000000000001', 'EV-0105', 'RIDEGO-QR-EV-0105', NULL, 'Trắng', 2025, 72),
 ('30000000-0000-4000-8000-000000000003', '20000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000001', 'EV-0027', 'RIDEGO-QR-EV-0027', '29MĐ-00027', 'Xám', 2025, 65),
 ('30000000-0000-4000-8000-000000000004', '20000000-0000-4000-8000-000000000003',
  '10000000-0000-4000-8000-000000000001', 'EV-0111', 'RIDEGO-QR-EV-0111', NULL, 'Xanh dương', 2025, 91),
 ('30000000-0000-4000-8000-000000000005', '20000000-0000-4000-8000-000000000002',
  '10000000-0000-4000-8000-000000000001', 'EV-0019', 'RIDEGO-QR-EV-0019', '29MĐ-00019', 'Đen', 2025, 54),

 -- Trạm Cổng Parabol
 ('30000000-0000-4000-8000-000000000006', '20000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000002', 'EV-0031', 'RIDEGO-QR-EV-0031', '29MĐ-00031', 'Trắng', 2025, 88),
 ('30000000-0000-4000-8000-000000000007', '20000000-0000-4000-8000-000000000003',
  '10000000-0000-4000-8000-000000000002', 'EV-0120', 'RIDEGO-QR-EV-0120', NULL, 'Bạc', 2025, 95),

 -- Trạm Thư viện Tạ Quang Bửu
 ('30000000-0000-4000-8000-000000000008', '20000000-0000-4000-8000-000000000002',
  '10000000-0000-4000-8000-000000000003', 'EV-0044', 'RIDEGO-QR-EV-0044', '29MĐ-00044', 'Xanh lá', 2025, 80),
 ('30000000-0000-4000-8000-000000000009', '20000000-0000-4000-8000-000000000003',
  '10000000-0000-4000-8000-000000000003', 'EV-0132', 'RIDEGO-QR-EV-0132', NULL, 'Đen', 2025, 76),

 -- Trạm KTX Bách khoa
 ('30000000-0000-4000-8000-000000000010', '20000000-0000-4000-8000-000000000001',
  '10000000-0000-4000-8000-000000000004', 'EV-0058', 'RIDEGO-QR-EV-0058', '29MĐ-00058', 'Xanh ngọc', 2025, 92);

-- 5. Sample History for An:
--    a) 1 completed trip (EV-0027: Trạm Bến Thành -> Trạm Nhà hát TP, 28 phút, 24.000đ) + review
INSERT INTO trips
    (id, trip_code, user_id, vehicle_id, pickup_station_id, started_at,
     pickup_battery_percent, hold_fee_vnd, rate_per_unit_vnd, billing_unit_minutes) VALUES
 ('50000000-0000-4000-8000-000000000001', 'TRP-DEMO-0001',
  '40000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000003',
  '10000000-0000-4000-8000-000000000001', now() - interval '2 days',
  72, 0, 8000, 15);

UPDATE trips
SET status = 'completed',
    return_station_id = '10000000-0000-4000-8000-000000000002',
    ended_at = started_at + interval '28 minutes',
    duration_minutes = 28,
    return_battery_percent = 65,
    billable_units = 2,
    surcharge_vnd = 8000
WHERE id = '50000000-0000-4000-8000-000000000001';

INSERT INTO reviews (trip_id, rating, comment) VALUES
 ('50000000-0000-4000-8000-000000000001', 5, 'Xe chạy êm, mở khóa bằng QR rất nhanh!');

--    b) 1 cancelled reservation (An cancelled EV-0019 earlier)
INSERT INTO reservations
    (id, reservation_code, user_id, vehicle_id, station_id, hold_minutes, expires_at) VALUES
 ('60000000-0000-4000-8000-000000000001', 'RES-DEMO-0001',
  '40000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000005',
  '10000000-0000-4000-8000-000000000001', 10, now() + interval '10 minutes');

UPDATE reservations
SET status = 'cancelled', cancel_reason = 'Đổi kế hoạch di chuyển'
WHERE id = '60000000-0000-4000-8000-000000000001';

-- 6. Sample Active Reservation for Bình (EV-0019 at Trạm Bến Thành -> shows "Đã đặt" for An!)
INSERT INTO reservations
    (id, reservation_code, user_id, vehicle_id, station_id, hold_minutes, expires_at) VALUES
 ('60000000-0000-4000-8000-000000000002', 'RES-DEMO-0002',
  '40000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000005',
  '10000000-0000-4000-8000-000000000001', 10, now() + interval '10 minutes');

COMMIT;
