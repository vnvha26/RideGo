import { ApiProperty } from '@nestjs/swagger';
import { IsEmail, Matches } from 'class-validator';
import { NormalizeEmail } from './email.transform';
import { IsStrongPassword } from './password.rules';

export class ForgotPasswordDto {
  @ApiProperty({ example: 'user@gmail.com' })
  @NormalizeEmail()
  @IsEmail({}, { message: 'Email không hợp lệ' })
  email: string;
}

export class ResetPasswordDto extends ForgotPasswordDto {
  @ApiProperty({ example: '123456', description: 'Mã 6 số đã gửi tới email' })
  @Matches(/^\d{6}$/, { message: 'Mã xác thực gồm 6 chữ số' })
  code: string;

  @ApiProperty({ example: 'Demo@456', minLength: 8 })
  @IsStrongPassword()
  password: string;
}
