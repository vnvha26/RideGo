import { ApiProperty } from '@nestjs/swagger';
import { Transform } from 'class-transformer';
import { IsEmail, Matches, MaxLength } from 'class-validator';
import { normalizePhone } from '../../common/phone';
import { NormalizeEmail } from './email.transform';

export class SendRegisterCodeDto {
  @ApiProperty({ example: 'user@gmail.com' })
  @NormalizeEmail()
  @IsEmail({}, { message: 'Email không hợp lệ' })
  @MaxLength(254)
  email: string;

  @ApiProperty({ example: '0912345678' })
  @Transform(({ value }) => normalizePhone(value))
  @Matches(/^\+84[35789]\d{8}$/, { message: 'Số điện thoại không hợp lệ' })
  phone: string;
}
