-- Demo-only seed. These stations, vehicles and plates are NOT real.
BEGIN;

INSERT INTO stations (id, code, name, address)
VALUES
 ('10000000-0000-4000-8000-000000000001', 'RG-HN-01', 'RideGo Station A', 'Sample address, Hanoi'),
 ('10000000-0000-4000-8000-000000000002', 'RG-HN-02', 'RideGo Station B', 'Sample address, Hanoi')
ON CONFLICT (id) DO NOTHING;

INSERT INTO vehicle_models
    (id, brand, model_name, vehicle_type, description, hourly_rate_vnd, daily_rate_vnd)
VALUES
 ('20000000-0000-4000-8000-000000000001', 'Honda', 'Vision Demo', 'scooter', 'Demo gasoline scooter', 25000, 140000),
 ('20000000-0000-4000-8000-000000000002', 'VinFast', 'E-Scooter Demo', 'electric_bike', 'Demo electric scooter', 20000, 120000)
ON CONFLICT (id) DO NOTHING;

INSERT INTO vehicles (id, model_id, station_id, license_plate, color, battery_percent)
VALUES
 ('30000000-0000-4000-8000-000000000001', '20000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000001', 'DEMO-HN-001', 'White', NULL),
 ('30000000-0000-4000-8000-000000000002', '20000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000001', 'DEMO-HN-002', 'Black', NULL),
 ('30000000-0000-4000-8000-000000000003', '20000000-0000-4000-8000-000000000002', '10000000-0000-4000-8000-000000000002', 'DEMO-HN-003', 'Green', 90)
ON CONFLICT (id) DO NOTHING;

COMMIT;
