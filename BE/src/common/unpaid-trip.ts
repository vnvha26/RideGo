import { ConflictException } from '@nestjs/common';
import { QueryResult, QueryResultRow } from 'pg';

type RunQuery = <T extends QueryResultRow>(
  sql: string,
  params?: unknown[],
) => Promise<QueryResult<T>>;

// Khách phải thanh toán hết các chuyến đã đi rồi mới được đặt hoặc thuê xe mới
export async function assertNoUnpaidTrip(
  runQuery: RunQuery,
  userId: string,
): Promise<void> {
  const res = await runQuery<{ trip_code: string; total_fee_vnd: string }>(
    `SELECT t.trip_code, t.total_fee_vnd
     FROM trips t
     WHERE t.user_id = $1::uuid
       AND t.status = 'completed'
       AND t.total_fee_vnd > 0
       AND NOT EXISTS (
         SELECT 1 FROM payments p
         WHERE p.trip_id = t.id AND p.status = 'succeeded'
       )
     ORDER BY t.started_at DESC
     LIMIT 1`,
    [userId],
  );
  const trip = res.rows[0];
  if (trip) {
    const fee = Number(trip.total_fee_vnd)
      .toString()
      .replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    throw new ConflictException(
      `Bạn chưa thanh toán chuyến ${trip.trip_code} (${fee}đ). Vui lòng thanh toán trước khi thuê xe mới.`,
    );
  }
}
