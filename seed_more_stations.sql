-- Thêm 15 trạm trong bán kính ~10 km quanh HUST (21.0044, 105.8450) và 126 xe,
-- đồng thời thêm 18 xe cho 3 trạm cũ quanh HUST (trạm KTX giữ nguyên)
-- và 17 xe đạp thường ở 9 trạm.
-- Chạy SAU seed.sql. Chạy lại nhiều lần không bị trùng (ON CONFLICT DO NOTHING).
-- Tọa độ là gần đúng, dùng cho dữ liệu demo.
SET client_encoding = 'UTF8';

BEGIN;

-- 1. Trạm
INSERT INTO stations (id, code, name, address, latitude, longitude, phone) VALUES
 ('10000000-0000-4000-8000-000000000005', 'ST-VBT', 'Trạm Vincom Bà Triệu', '191 Bà Triệu, Hà Nội',
  21.011300, 105.849700, '+84240000005'),
 ('10000000-0000-4000-8000-000000000006', 'ST-TNH', 'Trạm Công viên Thống Nhất', 'Đường Trần Nhân Tông, Hà Nội',
  21.017200, 105.844200, '+84240000006'),
 ('10000000-0000-4000-8000-000000000007', 'ST-GHN', 'Trạm Ga Hà Nội', '120 Lê Duẩn, Hà Nội',
  21.024500, 105.841200, '+84240000007'),
 ('10000000-0000-4000-8000-000000000008', 'ST-VMQ', 'Trạm Văn Miếu', '58 Quốc Tử Giám, Hà Nội',
  21.027700, 105.835500, '+84240000008'),
 ('10000000-0000-4000-8000-000000000009', 'ST-HKM', 'Trạm Hồ Hoàn Kiếm', 'Đường Đinh Tiên Hoàng, Hà Nội',
  21.029300, 105.853700, '+84240000009'),
 ('10000000-0000-4000-8000-000000000010', 'ST-TMC', 'Trạm Times City', '458 Minh Khai, Hà Nội',
  20.995000, 105.868000, '+84240000010'),
 ('10000000-0000-4000-8000-000000000011', 'ST-GBT', 'Trạm Bến xe Giáp Bát', 'Đường Giải Phóng, Hà Nội',
  20.980300, 105.841500, '+84240000011'),
 ('10000000-0000-4000-8000-000000000012', 'ST-RYC', 'Trạm Royal City', '72A Nguyễn Trãi, Hà Nội',
  21.003000, 105.815500, '+84240000012'),
 ('10000000-0000-4000-8000-000000000013', 'ST-LTE', 'Trạm Lotte Center', '54 Liễu Giai, Hà Nội',
  21.032200, 105.812500, '+84240000013'),
 ('10000000-0000-4000-8000-000000000014', 'ST-HTY', 'Trạm Hồ Tây', 'Đường Thanh Niên, Hà Nội',
  21.046500, 105.837500, '+84240000014'),
 ('10000000-0000-4000-8000-000000000015', 'ST-LDM', 'Trạm Linh Đàm', 'Khu đô thị Linh Đàm, Hà Nội',
  20.964500, 105.827000, '+84240000015'),
 ('10000000-0000-4000-8000-000000000016', 'ST-GLM', 'Trạm Bến xe Gia Lâm', 'Đường Ngô Gia Khảm, Hà Nội',
  21.048300, 105.878400, '+84240000016'),
 ('10000000-0000-4000-8000-000000000017', 'ST-ALB', 'Trạm Aeon Mall Long Biên', '27 Cổ Linh, Hà Nội',
  21.027000, 105.899000, '+84240000017'),
 ('10000000-0000-4000-8000-000000000018', 'ST-KNM', 'Trạm Keangnam Landmark 72', 'Đường Phạm Hùng, Hà Nội',
  21.016800, 105.783800, '+84240000018'),
 ('10000000-0000-4000-8000-000000000019', 'ST-VNU', 'Trạm ĐH Quốc gia Hà Nội', '144 Xuân Thủy, Hà Nội',
  21.037900, 105.782600, '+84240000019')
ON CONFLICT DO NOTHING;

-- 2. Xe: chỉ cần sửa cột so_xe nếu muốn đổi số lượng trước khi chạy lần đầu
WITH plan(station_code, so_xe) AS (VALUES
    -- Nhiều xe (10-15)
    ('ST-HKM', 15), ('ST-HTY', 15), ('ST-TMC', 14), ('ST-RYC', 13), ('ST-VNU', 13),
    ('ST-TNH', 12), ('ST-KNM', 12), ('ST-VBT', 11), ('ST-GBT', 10),
    -- Ít xe
    ('ST-ALB', 6), ('ST-GHN', 4), ('ST-LTE', 1),
    -- Hết xe
    ('ST-VMQ', 0), ('ST-LDM', 0), ('ST-GLM', 0)
),
units AS (
    SELECT s.id AS station_id,
           (1000 + row_number() OVER (ORDER BY s.code, g.i))::int AS n
    FROM plan p
    JOIN stations s ON s.code = p.station_code
    CROSS JOIN LATERAL generate_series(1, p.so_xe) AS g(i)
)
INSERT INTO vehicles
    (id, model_id, station_id, vehicle_code, qr_code, license_plate, color, model_year, battery_percent)
SELECT ('30000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       ('20000000-0000-4000-8000-' || lpad((n % 3 + 1)::text, 12, '0'))::uuid, -- 1: S1, 2: S3, 3: C2
       station_id,
       'EV-' || n,
       'RIDEGO-QR-EV-' || n,
       CASE WHEN n % 3 = 2 THEN NULL ELSE '29MĐ-' || lpad(n::text, 5, '0') END, -- xe đạp điện không có biển số
       (ARRAY['Xanh ngọc', 'Trắng', 'Xám', 'Xanh dương', 'Đen', 'Bạc', 'Xanh lá'])[n % 7 + 1],
       2025,
       40 + (n * 37) % 61 -- pin 40-100%
FROM units
ON CONFLICT DO NOTHING;

-- 3. Thêm xe cho trạm cũ để mỗi trạm có 8-10 xe (trạm KTX giữ nguyên 1 xe)
WITH plan(station_code, tu_so, them_xe) AS (VALUES
    ('ST-B1',  2000, 5),  -- 4 -> 9 xe
    ('ST-PRB', 2100, 7),  -- 3 -> 10 xe
    ('ST-TQB', 2200, 6)   -- 2 -> 8 xe
),
units AS (
    SELECT s.id AS station_id, p.tu_so + g.i AS n
    FROM plan p
    JOIN stations s ON s.code = p.station_code
    CROSS JOIN LATERAL generate_series(1, p.them_xe) AS g(i)
)
INSERT INTO vehicles
    (id, model_id, station_id, vehicle_code, qr_code, license_plate, color, model_year, battery_percent)
SELECT ('30000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       ('20000000-0000-4000-8000-' || lpad((n % 3 + 1)::text, 12, '0'))::uuid,
       station_id,
       'EV-' || n,
       'RIDEGO-QR-EV-' || n,
       CASE WHEN n % 3 = 2 THEN NULL ELSE '29MĐ-' || lpad(n::text, 5, '0') END,
       (ARRAY['Xanh ngọc', 'Trắng', 'Xám', 'Xanh dương', 'Đen', 'Bạc', 'Xanh lá'])[n % 7 + 1],
       2025,
       40 + (n * 37) % 61
FROM units
ON CONFLICT DO NOTHING;

-- 4. Xe đạp thường (bicycle): không có pin, không có biển số
INSERT INTO vehicle_models
    (id, brand, model_name, vehicle_type, description, image_url, max_range_km, max_speed_kmh,
     hold_fee_vnd, rate_per_unit_vnd, billing_unit_minutes) VALUES
 ('20000000-0000-4000-8000-000000000004', 'EcoBike', 'M1', 'bicycle',
  'Xe đạp thường gọn nhẹ, phù hợp đi quãng ngắn và dạo phố.',
  NULL, NULL, 20, 3000, 3000, 15)
ON CONFLICT DO NOTHING;

WITH plan(station_code, tu_so, them_xe) AS (VALUES
    ('ST-B1',  0, 1), ('ST-TQB', 10, 2),
    ('ST-VBT', 20, 2), ('ST-TNH', 30, 2), ('ST-GBT', 40, 3), ('ST-TMC', 50, 1),
    ('ST-RYC', 60, 2), ('ST-KNM', 70, 2), ('ST-VNU', 80, 2)
),
units AS (
    SELECT s.id AS station_id, p.tu_so + g.i AS n
    FROM plan p
    JOIN stations s ON s.code = p.station_code
    CROSS JOIN LATERAL generate_series(1, p.them_xe) AS g(i)
)
INSERT INTO vehicles
    (id, model_id, station_id, vehicle_code, qr_code, license_plate, color, model_year, battery_percent)
SELECT ('30000000-0000-4000-8000-' || lpad((3000 + n)::text, 12, '0'))::uuid,
       '20000000-0000-4000-8000-000000000004',
       station_id,
       'BK-' || lpad(n::text, 4, '0'),
       'RIDEGO-QR-BK-' || lpad(n::text, 4, '0'),
       NULL,
       (ARRAY['Xanh dương', 'Đỏ', 'Trắng', 'Đen'])[n % 4 + 1],
       2025,
       NULL
FROM units
ON CONFLICT DO NOTHING;

COMMIT;
