import { ApiProperty } from '@nestjs/swagger';
import {
  ArrayMaxSize,
  IsArray,
  IsInt,
  IsOptional,
  Max,
  Min,
} from 'class-validator';
import { RiderLocationDto } from './rider-location.dto';

export class CompleteTripDto extends RiderLocationDto {
  @ApiProperty({
    required: false,
    example: 2400,
    description: 'Quãng đường đã đi (mét) do GPS điện thoại đo, không ảnh hưởng tới tiền',
  })
  @IsOptional()
  @IsInt({ message: 'distanceMeters không hợp lệ' })
  @Min(0)
  @Max(1_000_000)
  distanceMeters?: number;

  @ApiProperty({
    required: false,
    example: [
      [21.0044, 105.8465],
      [21.0051, 105.8472],
    ],
    description: 'Đường đã đi: danh sách [vĩ độ, kinh độ] theo thứ tự, tối đa 1000 điểm',
  })
  @IsOptional()
  @IsArray()
  @ArrayMaxSize(1000)
  route?: number[][];
}
