import {
  ArgumentsHost,
  Catch,
  ExceptionFilter,
  HttpException,
  HttpStatus,
} from '@nestjs/common';
import { Response } from 'express';
import { DatabaseError } from 'pg';

@Catch()
export class PgExceptionFilter implements ExceptionFilter {
  catch(exception: unknown, host: ArgumentsHost) {
    const ctx = host.switchToHttp();
    const response = ctx.getResponse<Response>();

    if (exception instanceof HttpException) {
      const status = exception.getStatus();
      response.status(status).json(exception.getResponse());
      return;
    }

    if (exception instanceof DatabaseError) {
      const mapped = this.mapPgError(exception);
      response.status(mapped.statusCode).json(mapped);
      return;
    }

    console.error('Unhandled error:', exception);
    response.status(HttpStatus.INTERNAL_SERVER_ERROR).json({
      statusCode: HttpStatus.INTERNAL_SERVER_ERROR,
      message: 'Hệ thống đang gặp lỗi. Vui lòng thử lại sau.',
    });
  }

  private mapPgError(error: DatabaseError) {
    switch (error.code) {
      case '23505': // unique_violation
        return {
          statusCode: HttpStatus.CONFLICT,
          error: 'Conflict',
          message: this.friendlyUniqueMessage(error.constraint),
          constraint: error.constraint,
        };
      case '23514': // check_violation (including DB triggers)
        return {
          statusCode: HttpStatus.BAD_REQUEST,
          error: 'Bad Request',
          message: this.friendlyCheckMessage(error.message),
        };
      case '23503': // foreign_key_violation
        return {
          statusCode: HttpStatus.BAD_REQUEST,
          error: 'Bad Request',
          message: 'Dữ liệu liên quan không tồn tại',
        };
      case '22P02': // invalid_text_representation (e.g. invalid UUID)
        return {
          statusCode: HttpStatus.BAD_REQUEST,
          error: 'Bad Request',
          message: 'Mã không hợp lệ',
        };
      default:
        console.error('PostgreSQL error:', error);
        return {
          statusCode: HttpStatus.INTERNAL_SERVER_ERROR,
          error: 'Internal Server Error',
          message: 'Hệ thống đang gặp lỗi. Vui lòng thử lại sau.',
        };
    }
  }

  // Các trigger trong database báo lỗi bằng tiếng Anh, đổi sang câu khách hiểu được
  private friendlyCheckMessage(raw: string): string {
    const rules: [RegExp, string][] = [
      [/account is not active/i, 'Tài khoản đã bị khóa'],
      [
        /reservation is blocked/i,
        'Bạn đã hủy hoặc để hết giờ giữ xe từ 3 lần trong 24 giờ nên tạm thời chưa giữ xe trước được. Bạn vẫn có thể đến trạm quét QR để thuê.',
      ],
      [/another trip is ongoing/i, 'Bạn đang có một chuyến đi chưa kết thúc'],
      [/is currently reserved/i, 'Xe này đang được người khác giữ trước'],
      [/not available|not at (pickup )?station/i, 'Xe này hiện không khả dụng. Vui lòng chọn xe khác.'],
      [/ongoing trip|in use|currently on/i, 'Xe này đang được sử dụng. Vui lòng chọn xe khác.'],
      [/return station/i, 'Trạm này hiện không nhận trả xe'],
      [/payment|hold fee/i, 'Khoản thanh toán không hợp lệ. Vui lòng tải lại và thử lại.'],
    ];
    const match = rules.find(([pattern]) => pattern.test(raw));
    if (match) return match[1];
    console.error('Check violation:', raw);
    return 'Yêu cầu không hợp lệ. Vui lòng thử lại.';
  }

  private friendlyUniqueMessage(constraint?: string): string {
    switch (constraint) {
      case 'uq_users_email_normalized':
        return 'Email đã được đăng ký';
      case 'uq_users_phone':
        return 'Số điện thoại đã được đăng ký';
      case 'uq_one_active_reservation_per_vehicle':
        return 'Xe này đang được người khác giữ trước';
      case 'uq_one_active_reservation_per_user':
        return 'Bạn đang giữ một xe khác';
      case 'uq_one_ongoing_trip_per_vehicle':
        return 'Xe này đang được sử dụng';
      case 'uq_one_ongoing_trip_per_user':
        return 'Bạn đang có một chuyến đi chưa kết thúc';
      default:
        return 'Dữ liệu đã tồn tại';
    }
  }
}
