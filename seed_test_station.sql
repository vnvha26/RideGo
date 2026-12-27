-- Trạm 34 Trương Định (ST-TDH) và 8 xe, để thử thuê / trả xe trên máy thật.
-- Truyền tọa độ khi chạy: psql -v lat=20.994272 -v lng=105.848827 -f seed_test_station.sql
-- Chạy lại lần nữa: dời trạm tới tọa độ mới và đưa 8 xe thử về lại trạm này.
-- Không cần nữa thì ẩn trạm: UPDATE stations SET is_active = FALSE WHERE code = 'ST-TDH';
\set ON_ERROR_STOP on
SET client_encoding = 'UTF8';

BEGIN;

SELECT set_config('ridego.lat', :'lat', TRUE), set_config('ridego.lng', :'lng', TRUE) \g /dev/null

DO $$
BEGIN
    IF current_setting('ridego.lat')::numeric NOT BETWEEN 8 AND 24
       OR current_setting('ridego.lng')::numeric NOT BETWEEN 102 AND 110 THEN
        RAISE EXCEPTION 'Tọa độ không nằm ở Việt Nam (lat %, lng %). Kiểm tra lại, có thể bị đảo thứ tự.',
            current_setting('ridego.lat'), current_setting('ridego.lng');
    END IF;
END $$;

-- Đổi mã của trạm đã tạo từ bản cũ của file này
UPDATE stations SET code = 'ST-TDH' WHERE code = 'ST-TEST';

INSERT INTO stations (code, name, address, latitude, longitude)
VALUES ('ST-TDH', 'Trạm 34 Trương Định', '34 Trương Định, Phường Tương Mai, Hà Nội',
        current_setting('ridego.lat')::numeric, current_setting('ridego.lng')::numeric)
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name, address = EXCLUDED.address,
    latitude = EXCLUDED.latitude, longitude = EXCLUDED.longitude, is_active = TRUE;

INSERT INTO vehicles
    (model_id, station_id, vehicle_code, qr_code, license_plate, color, model_year, battery_percent)
SELECT vm.id, s.id, x.code, 'RIDEGO-QR-' || x.code, x.plate, x.color, 2025, x.battery
FROM (VALUES
    ('EV-9001', 'S1', '29MĐ-90001', 'Xanh ngọc', 92),
    ('EV-9002', 'S1', '29MĐ-90002', 'Trắng',     78),
    ('EV-9003', 'S3', '29MĐ-90003', 'Đen',       85),
    ('EV-9004', 'S3', '29MĐ-90004', 'Xám',       64),
    ('EV-9005', 'C2', NULL,         'Xanh dương', 97),
    ('EV-9006', 'C2', NULL,         'Bạc',       71),
    ('BK-9001', 'M1', NULL,         'Đỏ',        NULL),
    ('BK-9002', 'M1', NULL,         'Trắng',     NULL)
) AS x(code, model_name, plate, color, battery)
JOIN vehicle_models vm ON vm.model_name = x.model_name
JOIN stations s ON s.code = 'ST-TDH'
ON CONFLICT DO NOTHING;

-- Đưa xe thử về trạm này, trừ xe đang có người thuê hoặc giữ
UPDATE vehicles v
SET station_id = s.id
FROM stations s
WHERE s.code = 'ST-TDH'
  AND v.vehicle_code IN ('EV-9001', 'EV-9002', 'EV-9003', 'EV-9004', 'EV-9005', 'EV-9006', 'BK-9001', 'BK-9002')
  AND v.station_id <> s.id
  AND NOT EXISTS (SELECT 1 FROM trips t WHERE t.vehicle_id = v.id AND t.status = 'ongoing')
  AND NOT EXISTS (SELECT 1 FROM reservations r WHERE r.vehicle_id = v.id AND r.status = 'active');

COMMIT;

SELECT s.name AS tram, s.latitude, s.longitude, count(v.id) AS so_xe
FROM stations s
LEFT JOIN vehicles v ON v.station_id = s.id
WHERE s.code = 'ST-TDH'
GROUP BY s.id;
