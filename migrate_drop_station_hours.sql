-- Bỏ giờ mở / đóng cửa: mọi trạm hoạt động 24/7. Chạy lại nhiều lần không sao.
SET client_encoding = 'UTF8';

ALTER TABLE stations
    DROP CONSTRAINT IF EXISTS chk_station_hours,
    DROP COLUMN IF EXISTS open_time,
    DROP COLUMN IF EXISTS close_time;
