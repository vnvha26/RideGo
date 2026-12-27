import { BadRequestException, Injectable, NotFoundException } from '@nestjs/common';
import { DatabaseService } from '../database/database.service';
import { CreateReviewDto } from './dto/create-review.dto';

@Injectable()
export class ReviewsService {
  constructor(private readonly db: DatabaseService) {}

  async createOrUpdate(userId: string, dto: CreateReviewDto) {
    const tripRes = await this.db.query<{ id: string; status: string }>(
      `SELECT id, status FROM trips WHERE id = $1::uuid AND user_id = $2::uuid LIMIT 1`,
      [dto.tripId, userId],
    );
    const trip = tripRes.rows[0];
    if (!trip) {
      throw new NotFoundException('Không tìm thấy chuyến đi');
    }
    if (trip.status !== 'completed') {
      throw new BadRequestException('Chỉ có thể đánh giá chuyến đi đã hoàn thành');
    }

    const res = await this.db.query<{
      id: string;
      trip_id: string;
      rating: number;
      comment: string | null;
      created_at: string;
    }>(
      `INSERT INTO reviews (trip_id, rating, comment)
       VALUES ($1::uuid, $2, $3)
       ON CONFLICT (trip_id) DO UPDATE
       SET rating = EXCLUDED.rating,
           comment = EXCLUDED.comment
       RETURNING id, trip_id, rating, comment, created_at`,
      [trip.id, dto.rating, dto.comment?.trim() || null],
    );

    const row = res.rows[0];
    return {
      id: row.id,
      tripId: row.trip_id,
      rating: row.rating,
      comment: row.comment,
      createdAt: row.created_at,
    };
  }
}
