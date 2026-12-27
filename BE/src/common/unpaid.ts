import { ConflictException } from '@nestjs/common';
import { QueryResult, QueryResultRow } from 'pg';

type RunQuery = <T extends QueryResultRow>(
  sql: string,
  params?: unknown[],
) => Promise<QueryResult<T>>;

// Khách phải trả hết tiền chuyến đi và phí giữ xe còn nợ rồi mới được đặt hoặc thuê xe mới
export async function assertNothingUnpaid(
  runQuery: RunQuery,
  userId: string,
): Promise<void> {
  const res = await runQuery<{ kind: 'trip' | 'hold'; code: string; amount: string }>(
    `SELECT * FROM (
       SELECT 'trip' AS kind, t.trip_code AS code, t.total_fee_vnd AS amount, t.started_at AS at
       FROM trips t
       WHERE t.user_id = $1::uuid
         AND t.status = 'completed'
         AND t.total_fee_vnd > 0
         AND NOT EXISTS (
           SELECT 1 FROM payments p WHERE p.trip_id = t.id AND p.status = 'succeeded'
         )
       UNION ALL
       SELECT 'hold', r.reservation_code, r.hold_fee_vnd, r.created_at
       FROM reservations r
       WHERE r.user_id = $1::uuid
         AND r.status IN ('cancelled', 'expired')
         AND r.hold_fee_vnd > 0
         AND NOT EXISTS (
           SELECT 1 FROM payments p WHERE p.reservation_id = r.id AND p.status = 'succeeded'
         )
     ) unpaid
     ORDER BY at DESC
     LIMIT 1`,
    [userId],
  );
  const item = res.rows[0];
  if (item) {
    const what = item.kind === 'trip' ? 'chuyến' : 'phí giữ xe';
    const amount = Number(item.amount)
      .toString()
      .replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    throw new ConflictException(
      `Bạn chưa thanh toán ${what} ${item.code} (${amount}đ). Vui lòng thanh toán trước khi thuê xe mới.`,
    );
  }
}
