import { Injectable } from '@nestjs/common';
import { haversineMeters } from '../common/geo';
import { DatabaseService } from '../database/database.service';

interface StationRow {
  id: string;
  code: string;
  name: string;
  address: string;
  latitude: string;
  longitude: string;
  phone: string | null;
  available_vehicles: string;
  total_vehicles: string;
}

@Injectable()
export class StationsService {
  constructor(private readonly db: DatabaseService) {}

  async findAll(lat?: number, lng?: number) {
    const result = await this.db.query<StationRow>(
      `SELECT s.id, s.code, s.name, s.address, s.latitude, s.longitude,
              s.phone,
              count(v.id) FILTER (WHERE v.availability_status <> 'retired') AS total_vehicles,
              count(v.id) FILTER (
                WHERE v.availability_status = 'ready'
                  AND vm.is_active = TRUE
                  AND NOT EXISTS (
                    SELECT 1 FROM reservations r
                    WHERE r.vehicle_id = v.id AND r.status = 'active' AND r.expires_at > now()
                  )
                  AND NOT EXISTS (
                    SELECT 1 FROM trips t
                    WHERE t.vehicle_id = v.id AND t.status = 'ongoing'
                  )
              ) AS available_vehicles
       FROM stations s
       LEFT JOIN vehicles v ON v.station_id = s.id
       LEFT JOIN vehicle_models vm ON vm.id = v.model_id
       WHERE s.is_active = TRUE
       GROUP BY s.id
       ORDER BY s.code`,
    );

    const hasCoords =
      lat !== undefined &&
      lng !== undefined &&
      Number.isFinite(lat) &&
      Number.isFinite(lng);

    const stations = result.rows.map((row) => {
      const stationLat = Number(row.latitude);
      const stationLng = Number(row.longitude);
      const distanceMeters = hasCoords
        ? Math.round(haversineMeters(lat!, lng!, stationLat, stationLng))
        : null;

      return {
        id: row.id,
        code: row.code,
        name: row.name,
        address: row.address,
        latitude: stationLat,
        longitude: stationLng,
        phone: row.phone,
        availableVehicles: Number(row.available_vehicles),
        totalVehicles: Number(row.total_vehicles),
        distanceMeters,
      };
    });

    if (hasCoords) {
      stations.sort(
        (a, b) => (a.distanceMeters ?? Infinity) - (b.distanceMeters ?? Infinity),
      );
    }

    return stations;
  }
}
