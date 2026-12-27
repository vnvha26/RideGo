import { ApiProperty } from '@nestjs/swagger';
import { IsLatitude, IsLongitude, IsNumber } from 'class-validator';

// Vị trí hiện tại của khách, bắt buộc khi quét mã, mở khóa và trả xe
export class RiderLocationDto {
  @ApiProperty({ example: 21.0044, description: 'Vĩ độ hiện tại của khách' })
  @IsNumber({}, { message: 'Thiếu vị trí hiện tại' })
  @IsLatitude({ message: 'latitude không hợp lệ' })
  latitude: number;

  @ApiProperty({ example: 105.8465, description: 'Kinh độ hiện tại của khách' })
  @IsNumber({}, { message: 'Thiếu vị trí hiện tại' })
  @IsLongitude({ message: 'longitude không hợp lệ' })
  longitude: number;
}
