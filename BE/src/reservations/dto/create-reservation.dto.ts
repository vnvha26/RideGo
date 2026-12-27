import { ApiProperty } from '@nestjs/swagger';
import { IsUUID } from 'class-validator';

export class CreateReservationDto {
  @ApiProperty({ example: '30000000-0000-4000-8000-000000000001' })
  @IsUUID('4', { message: 'vehicleId không hợp lệ' })
  vehicleId: string;
}
