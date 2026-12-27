import {
  BadRequestException,
  ConflictException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { randomBytes } from 'crypto';
import { PoolClient } from 'pg';
import { haversineMeters } from '../common/geo';
import { assertNothingUnpaid } from '../common/unpaid';
import { DatabaseService } from '../database/database.service';
import { CompleteTripDto } from './dto/complete-trip.dto';
import { RiderLocationDto } from './dto/rider-location.dto';

// Khách phải đứng trong bán kính này quanh một trạm mới trả được xe.
// GPS điện thoại thường lệch 5-20 m nên không để nhỏ hơn khoảng 20 m.
const RETURN_RADIUS_METERS = 30;

// Khách phải đứng gần xe mới mở khóa được, để không ai dùng ảnh chụp mã QR mà thuê từ xa.
// Rộng hơn lúc trả vì trạm có nhiều xe xếp dài và GPS có thể lệch.
const UNLOCK_RADIUS_METERS = 50;

interface VehicleLookupRow {
  id: string;
  vehicle_code: string;
  qr_code: string;
  battery_percent: number | null;
  availability_status: string;
  brand: string;
  model_name: string;
  vehicle_type: string;
  hold_fee_vnd: string;
  rate_per_unit_vnd: string;
  billing_unit_minutes: number;
  model_active: boolean;
  station_id: string;
  station_name: string;
  station_address: string;
  station_latitude: string;
  station_longitude: string;
  station_active: boolean;
}

interface ActiveReservationRow {
  id: string;
  reservation_code: string;
  user_id: string;
  vehicle_id: string;
  vehicle_code: string;
  hold_fee_vnd: string;
}

interface TripDetailRow {
  id: string;
  trip_code: string;
  status: string;
  started_at: string;
  ended_at: string | null;
  elapsed_seconds: number;
  duration_minutes: number | null;
  pickup_battery_percent: number | null;
  return_battery_percent: number | null;
  distance_meters: number | null;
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
  return_station_id: string | null;
  return_station_name: string | null;
}

@Injectable()
export class TripsService {
  constructor(private readonly db: DatabaseService) {}

  async verifyQr(userId: string, rawCode: string, rider: RiderLocationDto) {
    const code = rawCode.trim();

    // 1) Lazy-expire stale reservations for this user
    await this.db.query(
      `UPDATE reservations
       SET status = 'expired'
       WHERE user_id = $1::uuid AND status = 'active' AND expires_at <= now()`,
      [userId],
    );

    // 2) Ensure user does not already have an ongoing trip
    const userOngoing = await this.db.query(
      `SELECT 1 FROM trips WHERE user_id = $1::uuid AND status = 'ongoing' LIMIT 1`,
      [userId],
    );
    if (userOngoing.rowCount && userOngoing.rowCount > 0) {
      throw new ConflictException('Bạn đang có một chuyến đi chưa kết thúc.');
    }
    await assertNothingUnpaid((sql, params) => this.db.query(sql, params), userId);

    // 3) Look up vehicle by qr_code OR vehicle_code (case-insensitive)
    const vehicleRes = await this.db.query<VehicleLookupRow>(
      `SELECT v.id, v.vehicle_code, v.qr_code, v.battery_percent, v.availability_status,
              vm.brand, vm.model_name, vm.vehicle_type,
              vm.hold_fee_vnd, vm.rate_per_unit_vnd, vm.billing_unit_minutes,
              vm.is_active AS model_active,
              s.id AS station_id, s.name AS station_name, s.address AS station_address,
              s.latitude AS station_latitude, s.longitude AS station_longitude,
              s.is_active AS station_active
       FROM vehicles v
       JOIN vehicle_models vm ON vm.id = v.model_id
       JOIN stations s ON s.id = v.station_id
       WHERE lower(btrim(v.qr_code)) = lower($1)
          OR lower(btrim(v.vehicle_code)) = lower($1)
       LIMIT 1`,
      [code],
    );

    const vehicle = vehicleRes.rows[0];
    if (!vehicle) {
      throw new NotFoundException(
        'Mã vừa quét không phải mã xe RideGo hợp lệ. Vui lòng kiểm tra lại.',
      );
    }

    // Expire any stale hold on this specific vehicle
    await this.db.query(
      `UPDATE reservations
       SET status = 'expired'
       WHERE vehicle_id = $1::uuid AND status = 'active' AND expires_at <= now()`,
      [vehicle.id],
    );

    // 4) Check vehicle & station readiness
    if (
      vehicle.availability_status !== 'ready' ||
      !vehicle.model_active ||
      !vehicle.station_active
    ) {
      // Khách vừa giữ chính xe này thì báo rõ là lượt giữ đã được hủy miễn phí
      const releasedHold = await this.db.query(
        `SELECT 1 FROM reservations
         WHERE user_id = $1::uuid AND vehicle_id = $2::uuid
           AND cancelled_by_system AND cancelled_at >= now() - interval '30 minutes'
         LIMIT 1`,
        [userId, vehicle.id],
      );
      throw new ConflictException(
        releasedHold.rowCount
          ? `Xe ${vehicle.vehicle_code} vừa chuyển sang bảo trì. Lượt giữ của bạn đã được hủy và không mất phí. Vui lòng chọn xe khác.`
          : `Xe ${vehicle.vehicle_code} hiện đang bảo trì hoặc không khả dụng.`,
      );
    }

    // 5) Check ongoing trip on this vehicle
    const vehicleOngoing = await this.db.query(
      `SELECT 1 FROM trips WHERE vehicle_id = $1::uuid AND status = 'ongoing' LIMIT 1`,
      [vehicle.id],
    );
    if (vehicleOngoing.rowCount && vehicleOngoing.rowCount > 0) {
      throw new ConflictException(
        `Xe ${vehicle.vehicle_code} hiện đang được người khác sử dụng.`,
      );
    }

    // 6) Check active reservation on this vehicle and on this user
    const resCheck = await this.db.query<ActiveReservationRow>(
      `SELECT r.id, r.reservation_code, r.user_id, r.vehicle_id, r.hold_fee_vnd, v.vehicle_code
       FROM reservations r
       JOIN vehicles v ON v.id = r.vehicle_id
       WHERE r.status = 'active' AND r.expires_at > now()
         AND (r.vehicle_id = $1::uuid OR r.user_id = $2::uuid)`,
      [vehicle.id, userId],
    );

    const vehicleHold = resCheck.rows.find((r) => r.vehicle_id === vehicle.id);
    if (vehicleHold && vehicleHold.user_id !== userId) {
      throw new ConflictException(
        `Xe ${vehicle.vehicle_code} đã được người khác giữ trước. Vui lòng chọn xe khác.`,
      );
    }

    const userHold = resCheck.rows.find((r) => r.user_id === userId);
    if (userHold && userHold.vehicle_id !== vehicle.id) {
      throw new ConflictException(
        `Xe vừa quét không khớp đặt chỗ của bạn (bạn đang giữ xe ${userHold.vehicle_code}).`,
      );
    }

    // 7) Rider must be standing next to the vehicle
    this.assertNearVehicle(vehicle, rider);

    const isReservedByMe = Boolean(vehicleHold && vehicleHold.user_id === userId);

    return {
      vehicleId: vehicle.id,
      vehicleCode: vehicle.vehicle_code,
      qrCode: vehicle.qr_code,
      displayName: `${vehicle.brand} ${vehicle.model_name}`,
      vehicleType: vehicle.vehicle_type,
      batteryPercent: vehicle.battery_percent,
      // Chỉ thu phí giữ xe khi khách đã đặt trước chính chiếc xe này
      holdFeeVnd: isReservedByMe ? Number(vehicleHold!.hold_fee_vnd) : 0,
      ratePerUnitVnd: Number(vehicle.rate_per_unit_vnd),
      billingUnitMinutes: vehicle.billing_unit_minutes,
      station: {
        id: vehicle.station_id,
        name: vehicle.station_name,
        address: vehicle.station_address,
      },
      matchedReservationId: isReservedByMe ? vehicleHold!.id : null,
      matchedReservationCode: isReservedByMe ? vehicleHold!.reservation_code : null,
      isReservedByMe,
    };
  }

  async startTrip(userId: string, vehicleId: string, rider: RiderLocationDto) {
    return this.db.transaction(async (client) => {
      // Lần bấm trước đã mở khóa xong nhưng app mất mạng nên chưa nhận được kết quả
      const started = await client.query<{ id: string }>(
        `SELECT id FROM trips
         WHERE user_id = $1::uuid AND vehicle_id = $2::uuid AND status = 'ongoing'`,
        [userId, vehicleId],
      );
      if (started.rows[0]) {
        return this.fetchTripDetail(client, started.rows[0].id);
      }

      // 1) Lazy-expire stale holds for user & vehicle
      await client.query(
        `UPDATE reservations
         SET status = 'expired'
         WHERE status = 'active' AND expires_at <= now()
           AND (user_id = $1::uuid OR vehicle_id = $2::uuid)`,
        [userId, vehicleId],
      );

      await assertNothingUnpaid((sql, params) => client.query(sql, params), userId);

      // 2) Lock vehicle row to prevent concurrent unlocks
      const vehicleRes = await client.query<VehicleLookupRow>(
        `SELECT v.id, v.vehicle_code, v.qr_code, v.battery_percent, v.availability_status,
                vm.brand, vm.model_name, vm.vehicle_type,
                vm.hold_fee_vnd, vm.rate_per_unit_vnd, vm.billing_unit_minutes,
                vm.is_active AS model_active,
                s.id AS station_id, s.name AS station_name, s.address AS station_address,
                s.latitude AS station_latitude, s.longitude AS station_longitude,
                s.is_active AS station_active
         FROM vehicles v
         JOIN vehicle_models vm ON vm.id = v.model_id
         JOIN stations s ON s.id = v.station_id
         WHERE v.id = $1::uuid
         FOR UPDATE OF v`,
        [vehicleId],
      );
      const vehicle = vehicleRes.rows[0];
      if (!vehicle) {
        throw new NotFoundException('Không tìm thấy xe');
      }
      if (
        vehicle.availability_status !== 'ready' ||
        !vehicle.model_active ||
        !vehicle.station_active
      ) {
        throw new ConflictException('Xe này hiện không khả dụng để mở khóa');
      }

      // 3) Check active reservations on vehicle / user
      const resCheck = await client.query<ActiveReservationRow>(
        `SELECT r.id, r.reservation_code, r.user_id, r.vehicle_id, r.hold_fee_vnd, v.vehicle_code
         FROM reservations r
         JOIN vehicles v ON v.id = r.vehicle_id
         WHERE r.status = 'active' AND r.expires_at > now()
           AND (r.vehicle_id = $1::uuid OR r.user_id = $2::uuid)
         FOR UPDATE OF r`,
        [vehicleId, userId],
      );

      const vehicleHold = resCheck.rows.find((r) => r.vehicle_id === vehicleId);
      if (vehicleHold && vehicleHold.user_id !== userId) {
        throw new ConflictException('Xe này đã được người khác giữ trước');
      }

      const userHold = resCheck.rows.find((r) => r.user_id === userId);
      if (userHold && userHold.vehicle_id !== vehicleId) {
        throw new ConflictException(
          `Bạn đang giữ xe ${userHold.vehicle_code}. Vui lòng mở khóa xe đã giữ hoặc hủy đặt xe trước.`,
        );
      }

      this.assertNearVehicle(vehicle, rider);

      // 4) If matched user's reservation, convert it BEFORE inserting trip (required by DB trigger)
      let reservationId: string | null = null;
      if (vehicleHold && vehicleHold.user_id === userId) {
        await client.query(
          `UPDATE reservations
           SET status = 'converted', converted_at = now()
           WHERE id = $1::uuid AND status = 'active'`,
          [vehicleHold.id],
        );
        reservationId = vehicleHold.id;
      }

      // 5) Insert ongoing trip with price snapshot
      const tripCode = this.generateTripCode();
      const insertRes = await client.query<{ id: string }>(
        `INSERT INTO trips
           (trip_code, user_id, vehicle_id, reservation_id, pickup_station_id,
            pickup_battery_percent, hold_fee_vnd, rate_per_unit_vnd, billing_unit_minutes)
         VALUES
           ($1, $2::uuid, $3::uuid, $4::uuid, $5::uuid, $6, $7, $8, $9)
         RETURNING id`,
        [
          tripCode,
          userId,
          vehicle.id,
          reservationId,
          vehicle.station_id,
          vehicle.battery_percent,
          reservationId ? Number(vehicleHold!.hold_fee_vnd) : 0,
          Number(vehicle.rate_per_unit_vnd),
          vehicle.billing_unit_minutes,
        ],
      );

      return this.fetchTripDetail(client, insertRes.rows[0].id);
    });
  }

  async getOngoing(userId: string) {
    const res = await this.db.query<TripDetailRow>(
      `${this.tripSelectSql()}
       WHERE t.user_id = $1::uuid AND t.status = 'ongoing'
       LIMIT 1`,
      [userId],
    );
    const row = res.rows[0];
    return {
      trip: row ? this.mapTrip(row) : null,
    };
  }

  async completeTrip(
    userId: string,
    tripId: string,
    dto: CompleteTripDto,
  ) {
    return this.db.transaction(async (client) => {
      // 1) Lock ongoing trip
      const tripRes = await client.query<{
        id: string;
        started_at: string;
        elapsed_seconds: number;
        pickup_battery_percent: number | null;
        hold_fee_vnd: string;
        rate_per_unit_vnd: string;
        billing_unit_minutes: number;
      }>(
        `SELECT id, started_at,
                GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (now() - started_at))))::int AS elapsed_seconds,
                pickup_battery_percent, hold_fee_vnd, rate_per_unit_vnd, billing_unit_minutes
         FROM trips
         WHERE id = $1::uuid AND user_id = $2::uuid AND status = 'ongoing'
         FOR UPDATE`,
        [tripId, userId],
      );
      const trip = tripRes.rows[0];
      if (!trip) {
        // Lần bấm trước đã trả xe xong nhưng app mất mạng nên chưa nhận được kết quả: trả lại đúng kết quả đó
        const done = await client.query(
          `SELECT 1 FROM trips
           WHERE id = $1::uuid AND user_id = $2::uuid AND status = 'completed'`,
          [tripId, userId],
        );
        if (done.rows.length > 0) {
          return this.fetchTripDetail(client, tripId);
        }
        throw new NotFoundException('Không tìm thấy chuyến đi đang hoạt động');
      }

      // 2) Find the nearest active station; the rider must be right next to it
      const returnStationId = await this.findReturnStation(
        client,
        dto.latitude,
        dto.longitude,
      );

      // 3) Compute duration & transparent block pricing
      const durationMinutes = Math.max(1, Math.ceil(trip.elapsed_seconds / 60));
      const { billableUnits, surchargeVnd } = this.calculateBilling(
        durationMinutes,
        trip.billing_unit_minutes,
        Number(trip.rate_per_unit_vnd),
      );

      // Simulate mild battery drop (~1% per 5 minutes, minimum 5%)
      const returnBattery =
        trip.pickup_battery_percent !== null
          ? Math.max(
              5,
              trip.pickup_battery_percent -
                Math.min(25, Math.floor(durationMinutes / 5)),
            )
          : null;

      // 4) Complete trip (DB trigger automatically moves vehicle to return_station_id & updates battery)
      await client.query(
        `UPDATE trips
         SET status = 'completed',
             return_station_id = $2::uuid,
             ended_at = now(),
             duration_minutes = $3,
             return_battery_percent = $4,
             billable_units = $5,
             surcharge_vnd = $6,
             distance_meters = $7,
             route = $8::jsonb
         WHERE id = $1::uuid`,
        [
          trip.id,
          returnStationId,
          durationMinutes,
          returnBattery,
          billableUnits,
          surchargeVnd,
          dto.distanceMeters ?? null,
          this.routeToJson(dto.route),
        ],
      );

      return this.fetchTripDetail(client, trip.id);
    });
  }

  // Bỏ các điểm sai định dạng thay vì báo lỗi, để đường đi hỏng không làm khách bị kẹt không trả được xe
  private routeToJson(route?: number[][]): string | null {
    const points = (route ?? []).filter(
      (p) =>
        Array.isArray(p) &&
        p.length === 2 &&
        p.every((n) => Number.isFinite(n)) &&
        Math.abs(p[0]) <= 90 &&
        Math.abs(p[1]) <= 180,
    );
    return points.length >= 2 ? JSON.stringify(points) : null;
  }

  // Xe đang rảnh luôn nằm ở trạm của nó nên so khoảng cách từ khách tới trạm
  private assertNearVehicle(vehicle: VehicleLookupRow, rider: RiderLocationDto) {
    const distance = haversineMeters(
      rider.latitude,
      rider.longitude,
      Number(vehicle.station_latitude),
      Number(vehicle.station_longitude),
    );
    if (distance > UNLOCK_RADIUS_METERS) {
      throw new BadRequestException(
        `Bạn đang cách xe ${vehicle.vehicle_code} khoảng ${this.formatMeters(distance)}. Hãy đến ${vehicle.station_name} rồi quét lại.`,
      );
    }
  }

  private formatMeters(meters: number): string {
    return meters < 1000 ? `${Math.ceil(meters)} m` : `${(meters / 1000).toFixed(1)} km`;
  }

  private async findReturnStation(
    client: PoolClient,
    latitude: number,
    longitude: number,
  ): Promise<string> {
    const res = await client.query<{
      id: string;
      name: string;
      latitude: string;
      longitude: string;
    }>(`SELECT id, name, latitude, longitude FROM stations WHERE is_active = TRUE`);

    let nearest: { id: string; name: string; distance: number } | null = null;
    for (const s of res.rows) {
      const distance = haversineMeters(
        latitude,
        longitude,
        Number(s.latitude),
        Number(s.longitude),
      );
      if (!nearest || distance < nearest.distance) {
        nearest = { id: s.id, name: s.name, distance };
      }
    }

    if (!nearest) {
      throw new BadRequestException('Hiện không có trạm nào đang hoạt động');
    }
    if (nearest.distance > RETURN_RADIUS_METERS) {
      const distanceText = this.formatMeters(nearest.distance);
      throw new BadRequestException(
        `Bạn đang cách ${nearest.name} (trạm gần nhất) ${distanceText}. Hãy đến trong vòng ${RETURN_RADIUS_METERS} m để trả xe.`,
      );
    }
    return nearest.id;
  }

  private calculateBilling(
    durationMinutes: number,
    unitMinutes: number,
    ratePerUnitVnd: number,
  ): { billableUnits: number; surchargeVnd: number } {
    const fullBlocks = Math.floor(durationMinutes / unitMinutes);
    const hasRemainder = durationMinutes % unitMinutes > 0;

    if (fullBlocks === 0) {
      return { billableUnits: 1, surchargeVnd: 0 };
    }
    return {
      billableUnits: fullBlocks,
      surchargeVnd: hasRemainder ? ratePerUnitVnd : 0,
    };
  }

  private tripSelectSql(): string {
    return `
      SELECT t.id, t.trip_code, t.status, t.started_at, t.ended_at,
             GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (COALESCE(t.ended_at, now()) - t.started_at))))::int AS elapsed_seconds,
             t.duration_minutes, t.pickup_battery_percent, t.return_battery_percent, t.distance_meters,
             t.hold_fee_vnd, t.rate_per_unit_vnd, t.billing_unit_minutes,
             t.billable_units, t.surcharge_vnd, t.total_fee_vnd,
             v.id AS vehicle_id, v.vehicle_code, vm.brand, vm.model_name, vm.vehicle_type,
             sp.id AS pickup_station_id, sp.name AS pickup_station_name,
             sr.id AS return_station_id, sr.name AS return_station_name
      FROM trips t
      JOIN vehicles v ON v.id = t.vehicle_id
      JOIN vehicle_models vm ON vm.id = v.model_id
      JOIN stations sp ON sp.id = t.pickup_station_id
      LEFT JOIN stations sr ON sr.id = t.return_station_id
    `;
  }

  private async fetchTripDetail(client: PoolClient, tripId: string) {
    const res = await client.query<TripDetailRow>(
      `${this.tripSelectSql()} WHERE t.id = $1::uuid`,
      [tripId],
    );
    return this.mapTrip(res.rows[0]);
  }

  private mapTrip(row: TripDetailRow) {
    const holdFeeVnd = Number(row.hold_fee_vnd);
    const ratePerUnitVnd = Number(row.rate_per_unit_vnd);
    const elapsedSeconds = Number(row.elapsed_seconds);
    const liveMinutes = Math.max(1, Math.ceil(elapsedSeconds / 60));
    const livePricing = this.calculateBilling(
      liveMinutes,
      row.billing_unit_minutes,
      ratePerUnitVnd,
    );
    const estimatedFeeVnd =
      row.total_fee_vnd !== null
        ? Number(row.total_fee_vnd)
        : holdFeeVnd +
          livePricing.billableUnits * ratePerUnitVnd +
          livePricing.surchargeVnd;

    return {
      id: row.id,
      tripCode: row.trip_code,
      status: row.status,
      startedAt: row.started_at,
      endedAt: row.ended_at,
      elapsedSeconds,
      durationMinutes: row.duration_minutes,
      pickupBatteryPercent: row.pickup_battery_percent,
      returnBatteryPercent: row.return_battery_percent,
      distanceMeters: row.distance_meters,
      holdFeeVnd,
      ratePerUnitVnd,
      billingUnitMinutes: row.billing_unit_minutes,
      billableUnits: row.billable_units,
      surchargeVnd: Number(row.surcharge_vnd),
      totalFeeVnd: row.total_fee_vnd !== null ? Number(row.total_fee_vnd) : null,
      estimatedFeeVnd,
      returnRadiusMeters: RETURN_RADIUS_METERS,
      vehicle: {
        id: row.vehicle_id,
        vehicleCode: row.vehicle_code,
        displayName: `${row.brand} ${row.model_name}`,
        vehicleType: row.vehicle_type,
      },
      pickupStation: {
        id: row.pickup_station_id,
        name: row.pickup_station_name,
      },
      returnStation:
        row.return_station_id && row.return_station_name
          ? { id: row.return_station_id, name: row.return_station_name }
          : null,
    };
  }

  private generateTripCode(): string {
    const now = new Date();
    const ymd = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}`;
    const suffix = randomBytes(2).toString('hex').toUpperCase();
    return `TRP-${ymd}-${suffix}`;
  }
}
