import { Injectable, NotFoundException } from '@nestjs/common';
import { DatabaseService } from '../database/database.service';

export interface VehicleQueryFilter {
  stationId?: string;
  vehicleType?: string;
  onlyAvailable?: boolean;
  search?: string;
}

interface VehicleListRow {
  id: string;
  vehicle_code: string;
  qr_code: string;
  license_plate: string | null;
  color: string | null;
  model_year: number | null;
  battery_percent: number | null;
  availability_status: string;
  live_status: string;
  model_id: string;
  brand: string;
  model_name: string;
  vehicle_type: string;
  description: string | null;
  max_range_km: number | null;
  max_speed_kmh: number | null;
  hold_fee_vnd: string;
  rate_per_unit_vnd: string;
  billing_unit_minutes: number;
  station_id: string;
  station_code: string;
  station_name: string;
  station_address: string;
  image_url: string | null;
}

interface VehicleDetailRow extends VehicleListRow {
  avg_rating: string | null;
  review_count: string;
}

@Injectable()
export class VehiclesService {
  constructor(private readonly db: DatabaseService) {}

  async findAll(filter: VehicleQueryFilter) {
    const conditions: string[] = [
      `s.is_active = TRUE`,
      `vm.is_active = TRUE`,
      `v.availability_status <> 'retired'`,
    ];
    const params: unknown[] = [];

    if (filter.stationId) {
      params.push(filter.stationId);
      conditions.push(`v.station_id = $${params.length}::uuid`);
    }

    if (filter.vehicleType) {
      params.push(filter.vehicleType);
      conditions.push(`vm.vehicle_type = $${params.length}`);
    }

    if (filter.search?.trim()) {
      params.push(`%${filter.search.trim()}%`);
      const idx = params.length;
      conditions.push(
        `(v.vehicle_code ILIKE $${idx} OR vm.brand ILIKE $${idx} OR vm.model_name ILIKE $${idx} OR s.name ILIKE $${idx})`,
      );
    }

    const liveStatusExpr = `
      CASE
        WHEN v.availability_status <> 'ready' THEN v.availability_status
        WHEN EXISTS (
          SELECT 1 FROM trips t
          WHERE t.vehicle_id = v.id AND t.status = 'ongoing'
        ) THEN 'in_use'
        WHEN EXISTS (
          SELECT 1 FROM reservations r
          WHERE r.vehicle_id = v.id AND r.status = 'active' AND r.expires_at > now()
        ) THEN 'reserved'
        ELSE 'available'
      END
    `;

    if (filter.onlyAvailable) {
      conditions.push(`(${liveStatusExpr}) = 'available'`);
    }

    const sql = `
      SELECT v.id, v.vehicle_code, v.qr_code, v.license_plate, v.color,
             v.model_year, v.battery_percent, v.availability_status,
             (${liveStatusExpr}) AS live_status,
             vm.id AS model_id, vm.brand, vm.model_name, vm.vehicle_type,
             vm.description, vm.image_url, vm.max_range_km, vm.max_speed_kmh,
             vm.hold_fee_vnd, vm.rate_per_unit_vnd, vm.billing_unit_minutes,
             s.id AS station_id, s.code AS station_code,
             s.name AS station_name, s.address AS station_address
      FROM vehicles v
      JOIN vehicle_models vm ON vm.id = v.model_id
      JOIN stations s ON s.id = v.station_id
      WHERE ${conditions.join(' AND ')}
      ORDER BY
        CASE WHEN (${liveStatusExpr}) = 'available' THEN 0 ELSE 1 END,
        v.battery_percent DESC NULLS LAST,
        v.vehicle_code ASC
    `;

    const result = await this.db.query<VehicleListRow>(sql, params);
    return result.rows.map((row) => this.mapVehicle(row));
  }

  async findOne(id: string) {
    const sql = `
      SELECT v.id, v.vehicle_code, v.qr_code, v.license_plate, v.color,
             v.model_year, v.battery_percent, v.availability_status,
             CASE
               WHEN v.availability_status <> 'ready' THEN v.availability_status
               WHEN EXISTS (
                 SELECT 1 FROM trips t
                 WHERE t.vehicle_id = v.id AND t.status = 'ongoing'
               ) THEN 'in_use'
               WHEN EXISTS (
                 SELECT 1 FROM reservations r
                 WHERE r.vehicle_id = v.id AND r.status = 'active' AND r.expires_at > now()
               ) THEN 'reserved'
               ELSE 'available'
             END AS live_status,
             vm.id AS model_id, vm.brand, vm.model_name, vm.vehicle_type,
             vm.description, vm.image_url, vm.max_range_km, vm.max_speed_kmh,
             vm.hold_fee_vnd, vm.rate_per_unit_vnd, vm.billing_unit_minutes,
             s.id AS station_id, s.code AS station_code,
             s.name AS station_name, s.address AS station_address,
             rt.avg_rating,
             COALESCE(rt.review_count, 0) AS review_count
      FROM vehicles v
      JOIN vehicle_models vm ON vm.id = v.model_id
      JOIN stations s ON s.id = v.station_id
      LEFT JOIN LATERAL (
        SELECT round(avg(rv.rating), 1) AS avg_rating, count(*) AS review_count
        FROM reviews rv
        JOIN trips t ON t.id = rv.trip_id
        JOIN vehicles v2 ON v2.id = t.vehicle_id
        WHERE v2.model_id = v.model_id
      ) rt ON TRUE
      WHERE v.id = $1::uuid
    `;

    const result = await this.db.query<VehicleDetailRow>(sql, [id]);
    const row = result.rows[0];
    if (!row) {
      throw new NotFoundException('Không tìm thấy xe');
    }

    return {
      ...this.mapVehicle(row),
      avgRating: row.avg_rating !== null ? Number(row.avg_rating) : null,
      reviewCount: Number(row.review_count),
    };
  }

  private mapVehicle(row: VehicleListRow) {
    return {
      id: row.id,
      vehicleCode: row.vehicle_code,
      qrCode: row.qr_code,
      licensePlate: row.license_plate,
      color: row.color,
      modelYear: row.model_year,
      batteryPercent: row.battery_percent,
      liveStatus: row.live_status,
      brand: row.brand,
      modelName: row.model_name,
      displayName: `${row.brand} ${row.model_name}`,
      vehicleType: row.vehicle_type,
      description: row.description,
      maxRangeKm: row.max_range_km,
      maxSpeedKmh: row.max_speed_kmh,
      holdFeeVnd: Number(row.hold_fee_vnd),
      ratePerUnitVnd: Number(row.rate_per_unit_vnd),
      billingUnitMinutes: row.billing_unit_minutes,
      imageUrl: row.image_url,
      station: {
        id: row.station_id,
        code: row.station_code,
        name: row.station_name,
        address: row.station_address,
      },
    };
  }
}
