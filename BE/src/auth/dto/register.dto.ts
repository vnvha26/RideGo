import { ApiProperty } from '@nestjs/swagger';
import { Transform } from 'class-transformer';
import { IsNotEmpty, IsString, Matches, MaxLength } from 'class-validator';
import { IsStrongPassword } from './password.rules';
import { SendRegisterCodeDto } from './send-register-code.dto';

export class RegisterDto extends SendRegisterCodeDto {
  @ApiProperty({ example: 'Nguyễn Văn B' })
  @Transform(({ value }) => (typeof value === 'string' ? value.trim() : value))
  @IsString()
  @IsNotEmpty({ message: 'Họ tên không được để trống' })
  @MaxLength(150)
  fullName: string;

  @ApiProperty({ example: 'Demo@123', minLength: 8 })
  @IsStrongPassword()
  password: string;

  @ApiProperty({ example: '123456', description: 'Mã 6 số đã gửi tới email' })
  @Matches(/^\d{6}$/, { message: 'Mã xác thực gồm 6 chữ số' })
  code: string;
}
