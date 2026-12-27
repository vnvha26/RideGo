import { ApiProperty } from '@nestjs/swagger';
import { IsNotEmpty, IsString, MaxLength } from 'class-validator';
import { RiderLocationDto } from './rider-location.dto';

export class VerifyQrDto extends RiderLocationDto {
  @ApiProperty({ example: 'EV-0012', description: 'Mã QR trên xe hoặc mã xe (vd EV-0012)' })
  @IsString()
  @IsNotEmpty({ message: 'Vui lòng nhập hoặc quét mã xe' })
  @MaxLength(100)
  code: string;
}
