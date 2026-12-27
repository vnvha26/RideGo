import {
  ConflictException,
  Injectable,
  Logger,
  NotFoundException,
} from '@nestjs/common';
import { Cron, CronExpression } from '@nestjs/schedule';
import { randomBytes } from 'crypto';
import { PoolClient } from 'pg';
import { assertNothingUnpaid } from '../common/unpaid';
import { DatabaseService } from '../database/database.service';
import { CreateReservationDto } from './dto/create-reservation.dto';

interface ReservationDetailRow {
  id: string;
  reservation_code: string;
  status: string;
  hold_minutes: number;
  hold_fee_vnd: string;
  expires_at: string;
  remaining_seconds: number;
  created_at: string;
  vehicle_id: string;
  vehicle_code: string;
  brand: string;
  model_name: string;
  vehicle_type: string;
  battery_percent: number | null;
  station_id: string;
  station_name: string;
  station_address: string;
}

@Injectable()
export class ReservationsService {
  private readonly logger = new Logger(ReservationsService.name);

  constructor(private readonly db: DatabaseService) {}

  async create(userId: string, dto: CreateReservationDto) {
    const holdMinutes = 10;

    return this.db.transaction(async (client) => {
      // 1) Lazy-expire stale active holds for this user or this vehicle
      await client.query(
        `UPDATE reservations
         SET status = 'expired'
         WHERE status = 'active'
           AND expires_at <= now()
           AND (user_id = $1::uuid OR vehicle_id = $2::uuid)`,
        [userId, dto.vehicleId],
      );

      await assertNothingUnpaid((sql, params) => client.query(sql, params), userId);

      // 2) Cooldown check: block re-reserving the exact same vehicle within 30 min of cancel/expire
      const cooldownRes = await client.query(
        `SELECT 1 FROM reservations
         WHERE user_id = $1::uuid
           AND vehicle_id = $2::uuid
           AND status IN ('cancelled', 'expired')
           AND COALESCE(cancelled_at, expired_at, updated_at) >= now() - interval '30 minutes'
         LIMIT 1`,
        [userId, dto.vehicleId],
      );
      if (cooldownRes.rowCount && cooldownRes.rowCount > 0) {
        throw new ConflictException(
          'Bạn vừa hủy hoặc để hết hạn giữ chiếc xe này. Vui lòng chọn xe khác hoặc thử lại sau 30 phút.',
        );
      }

      // 3) Look up vehicle's current station and hold fee (owed as soon as the hold is confirmed)
      const vehicleRes = await client.query<{ station_id: string; hold_fee_vnd: string }>(
        `SELECT v.station_id, vm.hold_fee_vnd
         FROM vehicles v
         JOIN vehicle_models vm ON vm.id = v.model_id
         WHERE v.id = $1::uuid`,
        [dto.vehicleId],
      );
      const vehicle = vehicleRes.rows[0];
      if (!vehicle) {
        throw new NotFoundException('Không tìm thấy xe');
      }

      // 4) Insert reservation (DB triggers & partial unique indexes enforce all rules)
      const code = this.generateReservationCode();
      const insertRes = await client.query<{ id: string }>(
        `INSERT INTO reservations
           (reservation_code, user_id, vehicle_id, station_id, hold_minutes, hold_fee_vnd, expires_at)
         VALUES
           ($1, $2::uuid, $3::uuid, $4::uuid, $5::int, $6, now() + make_interval(mins => $5::int))
         RETURNING id`,
        [
          code,
          userId,
          dto.vehicleId,
          vehicle.station_id,
          holdMinutes,
          Number(vehicle.hold_fee_vnd),
        ],
      );

      return this.fetchReservationDetail(client, insertRes.rows[0].id);
    });
  }

  async getActive(userId: string) {
    // Lazy-expire user's stale holds first
    await this.db.query(
      `UPDATE reservations
       SET status = 'expired'
       WHERE user_id = $1::uuid AND status = 'active' AND expires_at <= now()`,
      [userId],
    );

    const res = await this.db.query<ReservationDetailRow>(
      `SELECT r.id, r.reservation_code, r.status, r.hold_minutes, r.hold_fee_vnd,
              r.expires_at,
              GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (r.expires_at - now()))))::int AS remaining_seconds,
              r.created_at,
              v.id AS vehicle_id, v.vehicle_code, vm.brand, vm.model_name,
              vm.vehicle_type, v.battery_percent,
              s.id AS station_id, s.name AS station_name, s.address AS station_address
       FROM reservations r
       JOIN vehicles v ON v.id = r.vehicle_id
       JOIN vehicle_models vm ON vm.id = v.model_id
       JOIN stations s ON s.id = r.station_id
       WHERE r.user_id = $1::uuid AND r.status = 'active' AND r.expires_at > now()
       LIMIT 1`,
      [userId],
    );

    const row = res.rows[0];
    return {
      reservation: row ? this.mapRow(row) : null,
    };
  }

  async cancel(userId: string, reservationId: string, reason?: string) {
    await this.db.query(
      `UPDATE reservations
       SET status = 'expired'
       WHERE user_id = $1::uuid AND status = 'active' AND expires_at <= now()`,
      [userId],
    );

    const res = await this.db.query<{ id: string; cancelled_at: string }>(
      `UPDATE reservations
       SET status = 'cancelled', cancel_reason = $3
       WHERE id = $1::uuid AND user_id = $2::uuid AND status = 'active'
       RETURNING id, cancelled_at`,
      [reservationId, userId, reason?.trim() || 'Khách hàng tự hủy'],
    );

    const row = res.rows[0];
    if (!row) {
      throw new NotFoundException('Không tìm thấy lượt giữ xe đang hoạt động');
    }

    return {
      id: row.id,
      status: 'cancelled',
      cancelledAt: row.cancelled_at,
    };
  }

  @Cron(CronExpression.EVERY_MINUTE)
  async expireStaleReservations() {
    try {
      const res = await this.db.query<{ id: string }>(
        `UPDATE reservations
         SET status = 'expired'
         WHERE status = 'active' AND expires_at <= now()
         RETURNING id`,
      );
      if (res.rowCount && res.rowCount > 0) {
        this.logger.log(`Expired ${res.rowCount} stale reservation(s)`);
      }
    } catch (error) {
      this.logger.error('Failed to expire stale reservations', error);
    }
  }

  private async fetchReservationDetail(client: PoolClient, id: string) {
    const res = await client.query<ReservationDetailRow>(
      `SELECT r.id, r.reservation_code, r.status, r.hold_minutes, r.hold_fee_vnd,
              r.expires_at,
              GREATEST(0, FLOOR(EXTRACT(EPOCH FROM (r.expires_at - now()))))::int AS remaining_seconds,
              r.created_at,
              v.id AS vehicle_id, v.vehicle_code, vm.brand, vm.model_name,
              vm.vehicle_type, v.battery_percent,
              s.id AS station_id, s.name AS station_name, s.address AS station_address
       FROM reservations r
       JOIN vehicles v ON v.id = r.vehicle_id
       JOIN vehicle_models vm ON vm.id = v.model_id
       JOIN stations s ON s.id = r.station_id
       WHERE r.id = $1::uuid`,
      [id],
    );
    return this.mapRow(res.rows[0]);
  }

  private mapRow(row: ReservationDetailRow) {
    return {
      id: row.id,
      reservationCode: row.reservation_code,
      status: row.status,
      holdMinutes: row.hold_minutes,
      holdFeeVnd: Number(row.hold_fee_vnd),
      expiresAt: row.expires_at,
      remainingSeconds: Number(row.remaining_seconds),
      createdAt: row.created_at,
      vehicle: {
        id: row.vehicle_id,
        vehicleCode: row.vehicle_code,
        displayName: `${row.brand} ${row.model_name}`,
        vehicleType: row.vehicle_type,
        batteryPercent: row.battery_percent,
      },
      station: {
        id: row.station_id,
        name: row.station_name,
        address: row.station_address,
      },
    };
  }

  private generateReservationCode(): string {
    const now = new Date();
    const ymd = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}`;
    const suffix = randomBytes(2).toString('hex').toUpperCase();
    return `BK-${ymd}-${suffix}`;
  }
}
