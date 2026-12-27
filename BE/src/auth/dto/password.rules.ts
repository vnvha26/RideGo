import { applyDecorators } from '@nestjs/common';
import { IsString, Matches, MaxLength, MinLength } from 'class-validator';

// Giống hệt quy tắc trong app (AuthValidator.kt). Tối đa 72 vì bcrypt chỉ dùng 72 byte đầu.
export const IsStrongPassword = () =>
  applyDecorators(
    IsString(),
    MinLength(8, { message: 'Mật khẩu phải có ít nhất 8 ký tự' }),
    MaxLength(72, { message: 'Mật khẩu tối đa 72 ký tự' }),
    Matches(/^(?=.*\p{Lu})(?=.*\p{Ll})(?=.*\d)\S+$/u, {
      message:
        'Mật khẩu phải có chữ hoa, chữ thường, chữ số và không có khoảng trắng',
    }),
  );
