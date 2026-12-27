import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { IsInt, IsOptional, IsString, IsUUID, Max, MaxLength, Min } from 'class-validator';

export class CreateReviewDto {
  @ApiProperty({ example: '60000000-0000-4000-8000-000000000001' })
  @IsUUID('4', { message: 'tripId không hợp lệ' })
  tripId: string;

  @ApiProperty({ minimum: 1, maximum: 5, example: 5 })
  @IsInt({ message: 'Đánh giá phải là số nguyên từ 1 đến 5' })
  @Min(1, { message: 'Đánh giá tối thiểu là 1 sao' })
  @Max(5, { message: 'Đánh giá tối đa là 5 sao' })
  rating: number;

  @ApiPropertyOptional({ example: 'Xe chạy êm, pin khỏe!' })
  @IsOptional()
  @IsString()
  @MaxLength(2000)
  comment?: string;
}
