// Đưa mọi cách viết (0912 345 678, 84912345678, +84912345678) về một dạng +84912345678
// để một số điện thoại không đăng ký được hai tài khoản.
export function normalizePhone(raw: unknown): unknown {
  if (typeof raw !== 'string') return raw;
  const digits = raw.replace(/[\s.()-]/g, '');
  return digits.replace(/^(\+84|84|0)(?=\d{9}$)/, '+84');
}
