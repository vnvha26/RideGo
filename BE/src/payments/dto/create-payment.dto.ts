import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { IsIn, IsOptional, IsUUID } from 'class-validator';

export class CreatePaymentDto {
  @ApiPropertyOptional({ description: 'Trả tiền một chuyến đi. Chỉ gửi tripId HOẶC reservationId' })
  @IsOptional()
  @IsUUID('4', { message: 'tripId không hợp lệ' })
  tripId?: string;

  @ApiPropertyOptional({ description: 'Trả phí giữ xe của lượt đã hủy / hết hạn' })
  @IsOptional()
  @IsUUID('4', { message: 'reservationId không hợp lệ' })
  reservationId?: string;

  @ApiProperty({ enum: ['vnpay', 'momo'], example: 'vnpay' })
  @IsIn(['vnpay', 'momo'], { message: 'Phương thức thanh toán phải là vnpay hoặc momo' })
  method: 'vnpay' | 'momo';
}
