import { ApiProperty } from '@nestjs/swagger';
import { IsIn } from 'class-validator';

export class MockConfirmPaymentDto {
  @ApiProperty({ enum: ['succeeded', 'failed'], example: 'succeeded' })
  @IsIn(['succeeded', 'failed'], { message: 'result phải là succeeded hoặc failed' })
  result: 'succeeded' | 'failed';
}
