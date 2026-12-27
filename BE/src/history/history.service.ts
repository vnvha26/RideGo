import { Injectable, NotFoundException } from '@nestjs/common';
import { DatabaseService } from '../database/database.service';

interface HistoryItemRow {
  id: string;
  item_type: 'trip' | 'reservation';
  code: string;
  status: string;
  occurred_at: string;
  pickup_station_name: string;
  return_station_name: string | null;
  vehicle_id: string;
  vehicle_code: string;
  vehicle_name: string;
  vehicle_type: string;
  duration_minutes: number | null;
  distance_meters: number | null;
  total_fee_vnd: string;
  payment_status: string | null;
  payment_method: string | null;
  rating: number | null;
  cancelled_by_system: boolean;
}

interface HistoryTripDetailRow {
  id: string;
  trip_code: string;
  status: string;
  started_at: string;
  ended_at: string | null;
  duration_minutes: number | null;
  distance_meters: number | null;
  pickup_battery_percent: number | null;
  return_battery_percent: number | null;
  route: [number, number][] | null;
  hold_fee_vnd: string;
  rate_per_unit_vnd: string;
  billing_unit_minutes: number;
  billable_units: number | null;
  surcharge_vnd: string;
  total_fee_vnd: string | null;
  vehicle_id: string;
  vehicle_code: string;
  brand: string;
  model_name: string;
  vehicle_type: string;
  pickup_station_id: string;
  pickup_station_name: string;
  pickup_station_address: string;
  return_station_id: string | null;
  return_station_name: string | null;
  return_station_address: string | null;
  payment_id: string | null;
  payment_method: string | null;
  payment_status: string | null;
  paid_at: string | null;
  review_rating: number | null;
  review_comment: string | null;
}

@Injectable()
export class HistoryService {
  constructor(private readonly db: DatabaseService) {}

  async getHistory(userId: string, filter?: string) {
    // Lazy-expire stale reservations first so history is up to date
    await this.db.query(
      `UPDATE reservations
       SET status = 'expired'
       WHERE user_id = $1::uuid AND status = 'active' AND expires_at <= now()`,
      [userId],
    );

    const tripsSql = `
      SELECT t.id,
             'trip'::text AS item_type,
             t.trip_code AS code,
             t.status,
             t.started_at AS occurred_at,
             sp.name AS pickup_station_name,
             sr.name AS return_station_name,
             v.id AS vehicle_id,
             v.vehicle_code,
             (vm.brand || ' ' || vm.model_name) AS vehicle_name,
             vm.vehicle_type,
             t.duration_minutes,
             t.distance_meters,
             COALESCE(t.total_fee_vnd, 0)::text AS total_fee_vnd,
             p.status AS payment_status,
             p.method AS payment_method,
             rv.rating,
             FALSE AS cancelled_by_system
      FROM trips t
      JOIN vehicles v ON v.id = t.vehicle_id
      JOIN vehicle_models vm ON vm.id = v.model_id
      JOIN stations sp ON sp.id = t.pickup_station_id
      LEFT JOIN stations sr ON sr.id = t.return_station_id
      LEFT JOIN LATERAL (
        SELECT status, method
        FROM payments
        WHERE trip_id = t.id
        ORDER BY CASE WHEN status = 'succeeded' THEN 0 ELSE 1 END, created_at DESC
        LIMIT 1
      ) p ON TRUE
      LEFT JOIN reviews rv ON rv.trip_id = t.id
      WHERE t.user_id = $1::uuid AND t.status = 'completed'
    `;

    const cancelledResSql = `
      SELECT r.id,
             'reservation'::text AS item_type,
             r.reservation_code AS code,
             r.status,
             r.created_at AS occurred_at,
             s.name AS pickup_station_name,
             NULL::text AS return_station_name,
             v.id AS vehicle_id,
             v.vehicle_code,
             (vm.brand || ' ' || vm.model_name) AS vehicle_name,
             vm.vehicle_type,
             NULL::int AS duration_minutes,
             NULL::int AS distance_meters,
             r.hold_fee_vnd::text AS total_fee_vnd,
             p.status AS payment_status,
             p.method AS payment_method,
             NULL::smallint AS rating,
             r.cancelled_by_system
      FROM reservations r
      JOIN vehicles v ON v.id = r.vehicle_id
      JOIN vehicle_models vm ON vm.id = v.model_id
      JOIN stations s ON s.id = r.station_id
      LEFT JOIN LATERAL (
        SELECT status, method
        FROM payments
        WHERE reservation_id = r.id
        ORDER BY CASE WHEN status = 'succeeded' THEN 0 ELSE 1 END, created_at DESC
        LIMIT 1
      ) p ON TRUE
      WHERE r.user_id = $1::uuid AND r.status IN ('cancelled', 'expired')
    `;

    const normalized = filter?.trim().toLowerCase();
    let sql: string;
    // Chuyến chưa thanh toán thì chưa tính là hoàn thành
    if (normalized === 'completed') {
      sql = `${tripsSql} AND (p.status = 'succeeded' OR t.total_fee_vnd = 0) ORDER BY occurred_at DESC LIMIT 50`;
    } else if (normalized === 'unpaid') {
      sql = `
        SELECT * FROM (
          (${tripsSql} AND p.status IS DISTINCT FROM 'succeeded' AND t.total_fee_vnd > 0)
          UNION ALL
          (${cancelledResSql} AND p.status IS DISTINCT FROM 'succeeded' AND r.hold_fee_vnd > 0)
        ) unpaid
        ORDER BY occurred_at DESC
        LIMIT 50
      `;
    } else if (normalized === 'cancelled') {
      sql = `${cancelledResSql} ORDER BY occurred_at DESC LIMIT 50`;
    } else {
      sql = `
        SELECT * FROM (
          (${tripsSql})
          UNION ALL
          (${cancelledResSql})
        ) combined
        ORDER BY occurred_at DESC
        LIMIT 50
      `;
    }

    const res = await this.db.query<HistoryItemRow>(sql, [userId]);
    return res.rows.map((row) => ({
      id: row.id,
      itemType: row.item_type,
      code: row.code,
      status: row.status,
      occurredAt: row.occurred_at,
      pickupStationName: row.pickup_station_name,
      returnStationName: row.return_station_name,
      vehicleId: row.vehicle_id,
      vehicleCode: row.vehicle_code,
      vehicleName: row.vehicle_name,
      vehicleType: row.vehicle_type,
      durationMinutes: row.duration_minutes,
      distanceMeters: row.distance_meters,
      totalFeeVnd: Number(row.total_fee_vnd),
      paymentStatus: row.payment_status,
      paymentMethod: row.payment_method,
      rating: row.rating,
      cancelledBySystem: row.cancelled_by_system,
    }));
  }

  async getTripDetail(userId: string, tripId: string) {
    const res = await this.db.query<HistoryTripDetailRow>(
      `SELECT t.id, t.trip_code, t.status, t.started_at, t.ended_at,
              t.duration_minutes, t.pickup_battery_percent, t.return_battery_percent,
              t.distance_meters, t.route,
              t.hold_fee_vnd, t.rate_per_unit_vnd, t.billing_unit_minutes,
              t.billable_units, t.surcharge_vnd, t.total_fee_vnd,
              v.id AS vehicle_id, v.vehicle_code, vm.brand, vm.model_name, vm.vehicle_type,
              sp.id AS pickup_station_id, sp.name AS pickup_station_name, sp.address AS pickup_station_address,
              sr.id AS return_station_id, sr.name AS return_station_name, sr.address AS return_station_address,
              p.id AS payment_id, p.method AS payment_method, p.status AS payment_status, p.paid_at,
              rv.rating AS review_rating, rv.comment AS review_comment
       FROM trips t
       JOIN vehicles v ON v.id = t.vehicle_id
       JOIN vehicle_models vm ON vm.id = v.model_id
       JOIN stations sp ON sp.id = t.pickup_station_id
       LEFT JOIN stations sr ON sr.id = t.return_station_id
       LEFT JOIN LATERAL (
         SELECT id, method, status, paid_at
         FROM payments
         WHERE trip_id = t.id
         ORDER BY CASE WHEN status = 'succeeded' THEN 0 ELSE 1 END, created_at DESC
         LIMIT 1
       ) p ON TRUE
       LEFT JOIN reviews rv ON rv.trip_id = t.id
       WHERE t.id = $1::uuid AND t.user_id = $2::uuid
       LIMIT 1`,
      [tripId, userId],
    );

    const row = res.rows[0];
    if (!row) {
      throw new NotFoundException('Không tìm thấy chuyến đi');
    }

    return {
      id: row.id,
      tripCode: row.trip_code,
      status: row.status,
      startedAt: row.started_at,
      endedAt: row.ended_at,
      durationMinutes: row.duration_minutes,
      distanceMeters: row.distance_meters,
      pickupBatteryPercent: row.pickup_battery_percent,
      returnBatteryPercent: row.return_battery_percent,
      route: row.route ?? [],
      holdFeeVnd: Number(row.hold_fee_vnd),
      ratePerUnitVnd: Number(row.rate_per_unit_vnd),
      billingUnitMinutes: row.billing_unit_minutes,
      billableUnits: row.billable_units,
      surchargeVnd: Number(row.surcharge_vnd),
      totalFeeVnd: row.total_fee_vnd !== null ? Number(row.total_fee_vnd) : 0,
      vehicle: {
        id: row.vehicle_id,
        vehicleCode: row.vehicle_code,
        displayName: `${row.brand} ${row.model_name}`,
        vehicleType: row.vehicle_type,
      },
      pickupStation: {
        id: row.pickup_station_id,
        name: row.pickup_station_name,
        address: row.pickup_station_address,
      },
      returnStation:
        row.return_station_id && row.return_station_name
          ? {
              id: row.return_station_id,
              name: row.return_station_name,
              address: row.return_station_address,
            }
          : null,
      payment: row.payment_id
        ? {
            id: row.payment_id,
            method: row.payment_method,
            status: row.payment_status,
            paidAt: row.paid_at,
          }
        : null,
      review:
        row.review_rating !== null
          ? {
              rating: row.review_rating,
              comment: row.review_comment,
            }
          : null,
    };
  }
}
