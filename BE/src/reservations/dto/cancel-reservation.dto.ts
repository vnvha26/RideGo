import { ApiPropertyOptional } from '@nestjs/swagger';
import { IsOptional, IsString, MaxLength } from 'class-validator';

export class CancelReservationDto {
  @ApiPropertyOptional({ example: 'Đổi kế hoạch di chuyển' })
  @IsOptional()
  @IsString()
  @MaxLength(255)
  reason?: string;
}
