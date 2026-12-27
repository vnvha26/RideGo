import { Transform } from 'class-transformer';

// Email không phân biệt hoa thường, database cũng lưu dạng chữ thường
export const NormalizeEmail = () =>
  Transform(({ value }) =>
    typeof value === 'string' ? value.trim().toLowerCase() : value,
  );
