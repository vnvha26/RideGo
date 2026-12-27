import {
  BadRequestException,
  ConflictException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { randomBytes } from 'crypto';
import { PoolClient } from 'pg';
import { DatabaseService } from '../database/database.service';
import { CreatePaymentDto } from './dto/create-payment.dto';

interface PaymentRow {
  id: string;
  trip_id: string | null;
  reservation_id: string | null;
  method: string;
  amount_vnd: string;
  status: string;
  provider_order_id: string;
  provider_transaction_id: string | null;
  paid_at: string | null;
  created_at: string;
}

@Injectable()
export class PaymentsService {
  constructor(private readonly db: DatabaseService) {}

  async create(userId: string, dto: CreatePaymentDto) {
    if (Boolean(dto.tripId) === Boolean(dto.reservationId)) {
      throw new BadRequestException('Cần gửi đúng một trong hai: tripId hoặc reservationId');
    }

    return this.db.transaction(async (client) => {
      const amountVnd = dto.tripId
        ? await this.getTripAmount(client, userId, dto.tripId)
        : await this.getHoldFeeAmount(client, userId, dto.reservationId!);

      const paidCheck = await client.query<{ id: string }>(
        `SELECT id FROM payments
         WHERE (trip_id = $1::uuid OR reservation_id = $2::uuid) AND status = 'succeeded'
         LIMIT 1`,
        [dto.tripId ?? null, dto.reservationId ?? null],
      );
      if (paidCheck.rowCount && paidCheck.rowCount > 0) {
        throw new ConflictException('Khoản này đã được thanh toán thành công');
      }

      const orderId = `${dto.method.toUpperCase()}-${Date.now()}-${randomBytes(2).toString('hex').toUpperCase()}`;
      const insertRes = await client.query<PaymentRow>(
        `INSERT INTO payments
           (trip_id, reservation_id, method, amount_vnd, status, provider_order_id, expires_at)
         VALUES ($1::uuid, $2::uuid, $3, $4, 'pending', $5, now() + interval '15 minutes')
         RETURNING id, trip_id, reservation_id, method, amount_vnd, status, provider_order_id,
                   provider_transaction_id, paid_at, created_at`,
        [dto.tripId ?? null, dto.reservationId ?? null, dto.method, amountVnd, orderId],
      );

      return this.mapPayment(insertRes.rows[0]);
    });
  }

  private async getTripAmount(client: PoolClient, userId: string, tripId: string) {
    const res = await client.query<{ status: string; total_fee_vnd: string | null }>(
      `SELECT status, total_fee_vnd
       FROM trips
       WHERE id = $1::uuid AND user_id = $2::uuid
       FOR UPDATE`,
      [tripId, userId],
    );
    const trip = res.rows[0];
    if (!trip) {
      throw new NotFoundException('Không tìm thấy chuyến đi');
    }
    if (trip.status !== 'completed' || trip.total_fee_vnd === null) {
      throw new BadRequestException('Chỉ có thể thanh toán cho chuyến đi đã kết thúc');
    }
    return Number(trip.total_fee_vnd);
  }

  // Lượt giữ xe đã thành chuyến đi thì phí nằm trong tiền chuyến, không trả riêng
  private async getHoldFeeAmount(client: PoolClient, userId: string, reservationId: string) {
    const res = await client.query<{ status: string; hold_fee_vnd: string }>(
      `SELECT status, hold_fee_vnd
       FROM reservations
       WHERE id = $1::uuid AND user_id = $2::uuid
       FOR UPDATE`,
      [reservationId, userId],
    );
    const reservation = res.rows[0];
    if (!reservation) {
      throw new NotFoundException('Không tìm thấy lượt giữ xe');
    }
    if (!['cancelled', 'expired'].includes(reservation.status)) {
      throw new BadRequestException('Chỉ trả riêng phí giữ xe khi lượt giữ đã hủy hoặc hết hạn');
    }
    if (Number(reservation.hold_fee_vnd) <= 0) {
      throw new BadRequestException('Lượt giữ xe này không có phí');
    }
    return Number(reservation.hold_fee_vnd);
  }

  async mockConfirm(userId: string, paymentId: string, result: 'succeeded' | 'failed') {
    return this.db.transaction(async (client) => {
      const payRes = await client.query<PaymentRow & { user_id: string }>(
        `SELECT p.id, p.trip_id, p.reservation_id, p.method, p.amount_vnd, p.status,
                p.provider_order_id, p.provider_transaction_id, p.paid_at, p.created_at,
                COALESCE(t.user_id, r.user_id) AS user_id
         FROM payments p
         LEFT JOIN trips t ON t.id = p.trip_id
         LEFT JOIN reservations r ON r.id = p.reservation_id
         WHERE p.id = $1::uuid AND COALESCE(t.user_id, r.user_id) = $2::uuid
         FOR UPDATE OF p`,
        [paymentId, userId],
      );
      const payment = payRes.rows[0];
      if (!payment) {
        throw new NotFoundException('Không tìm thấy giao dịch thanh toán');
      }
      if (payment.status !== 'pending') {
        return this.mapPayment(payment);
      }

      const providerTxnId =
        result === 'succeeded'
          ? `MOCK-${payment.method.toUpperCase()}-${randomBytes(4).toString('hex').toUpperCase()}`
          : null;

      const updated = await client.query<PaymentRow>(
        result === 'succeeded'
          ? `UPDATE payments
             SET status = 'succeeded',
                 provider_transaction_id = $2,
                 provider_response_code = '00',
                 paid_at = now()
             WHERE id = $1::uuid
             RETURNING id, trip_id, reservation_id, method, amount_vnd, status, provider_order_id,
                       provider_transaction_id, paid_at, created_at`
          : `UPDATE payments
             SET status = 'failed',
                 provider_response_code = '99',
                 failure_reason = 'Người dùng mô phỏng thanh toán thất bại'
             WHERE id = $1::uuid
             RETURNING id, trip_id, reservation_id, method, amount_vnd, status, provider_order_id,
                       provider_transaction_id, paid_at, created_at`,
        result === 'succeeded' ? [payment.id, providerTxnId] : [payment.id],
      );

      const idempotencyKey = `mock:${payment.id}:${result}:${Date.now()}`;
      await client.query(
        `INSERT INTO payment_events
           (payment_id, provider, event_type, idempotency_key, signature_valid, payload, processing_result, processed_at)
         VALUES
           ($1::uuid, $2, 'ipn', $3, TRUE, $4::jsonb, $5, now())`,
        [
          payment.id,
          payment.method,
          idempotencyKey,
          JSON.stringify({
            mock: true,
            orderId: payment.provider_order_id,
            transactionId: providerTxnId,
            result,
          }),
          result,
        ],
      );

      return this.mapPayment(updated.rows[0]);
    });
  }

  async getByTrip(userId: string, tripId: string) {
    const res = await this.db.query<PaymentRow>(
      `SELECT p.id, p.trip_id, p.reservation_id, p.method, p.amount_vnd, p.status,
              p.provider_order_id, p.provider_transaction_id, p.paid_at, p.created_at
       FROM payments p
       JOIN trips t ON t.id = p.trip_id
       WHERE p.trip_id = $1::uuid AND t.user_id = $2::uuid
       ORDER BY CASE WHEN p.status = 'succeeded' THEN 0 ELSE 1 END, p.created_at DESC
       LIMIT 1`,
      [tripId, userId],
    );
    const row = res.rows[0];
    return {
      payment: row ? this.mapPayment(row) : null,
    };
  }

  private mapPayment(row: PaymentRow) {
    return {
      id: row.id,
      tripId: row.trip_id,
      reservationId: row.reservation_id,
      method: row.method,
      amountVnd: Number(row.amount_vnd),
      status: row.status,
      providerOrderId: row.provider_order_id,
      providerTransactionId: row.provider_transaction_id,
      paidAt: row.paid_at,
      createdAt: row.created_at,
    };
  }
}
