-- Lưu quãng đường và đường đã đi của mỗi chuyến.
-- Dành cho database đang có dữ liệu, chạy SAU migrate_waive_hold_fee.sql. Chạy lại nhiều lần không sao.
-- Các chuyến cũ không có dữ liệu GPS nên để NULL, app sẽ không hiện phần này.
SET client_encoding = 'UTF8';

ALTER TABLE trips
    ADD COLUMN IF NOT EXISTS distance_meters INTEGER CHECK (distance_meters >= 0),
    ADD COLUMN IF NOT EXISTS route JSONB;
