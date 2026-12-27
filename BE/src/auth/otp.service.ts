import { BadRequestException, HttpException, HttpStatus, Injectable } from '@nestjs/common';
import { randomInt } from 'crypto';

export type OtpPurpose = 'register' | 'reset';

export const OTP_TTL_MINUTES = 10;
export const OTP_RESEND_SECONDS = 60;
const MAX_WRONG_ATTEMPTS = 5;
const MAX_SENDS_PER_HOUR = 5;
const HOUR_MS = 60 * 60 * 1000;

interface OtpEntry {
  code: string | null; // null: mã đã dùng, hết lượt nhập hoặc gửi email lỗi
  expiresAt: number;
  wrongAttempts: number;
  sentAt: number[]; // các lần gửi trong 1 giờ qua
}

/**
 * Mã xác thực 6 số, giữ trong bộ nhớ vì chỉ sống 10 phút.
 * Khởi động lại backend thì mã cũ mất, khách bấm gửi lại là có mã mới.
 */
@Injectable()
export class OtpService {
  private readonly entries = new Map<string, OtpEntry>();

  create(purpose: OtpPurpose, email: string): string {
    const now = Date.now();
    this.removeOld(now);

    const key = this.key(purpose, email);
    const sentAt = (this.entries.get(key)?.sentAt ?? []).filter((t) => now - t < HOUR_MS);
    const last = sentAt[sentAt.length - 1];
    if (last && now - last < OTP_RESEND_SECONDS * 1000) {
      const wait = Math.ceil((OTP_RESEND_SECONDS * 1000 - (now - last)) / 1000);
      this.tooMany(`Mã vừa được gửi. Vui lòng đợi ${wait} giây để gửi lại.`);
    }
    if (sentAt.length >= MAX_SENDS_PER_HOUR) {
      this.tooMany('Bạn đã yêu cầu mã quá nhiều lần. Vui lòng thử lại sau 1 giờ.');
    }

    const code = String(randomInt(0, 1_000_000)).padStart(6, '0');
    this.entries.set(key, {
      code,
      expiresAt: now + OTP_TTL_MINUTES * 60 * 1000,
      wrongAttempts: 0,
      sentAt: [...sentAt, now],
    });
    return code;
  }

  /** Báo lỗi nếu mã sai hoặc hết hạn. Mã đúng vẫn dùng lại được cho tới khi gọi consume(). */
  check(purpose: OtpPurpose, email: string, code: string): void {
    const entry = this.entries.get(this.key(purpose, email));
    if (!entry?.code || entry.expiresAt < Date.now()) {
      throw new BadRequestException('Mã đã hết hạn hoặc không còn hiệu lực. Vui lòng gửi lại mã mới.');
    }
    if (entry.code === code) return;

    entry.wrongAttempts++;
    const left = MAX_WRONG_ATTEMPTS - entry.wrongAttempts;
    if (left <= 0) {
      entry.code = null;
      throw new BadRequestException('Bạn đã nhập sai quá nhiều lần. Vui lòng gửi lại mã mới.');
    }
    throw new BadRequestException(`Mã xác thực không đúng. Bạn còn ${left} lần thử.`);
  }

  consume(purpose: OtpPurpose, email: string): void {
    const entry = this.entries.get(this.key(purpose, email));
    if (entry) entry.code = null;
  }

  /** Email gửi lỗi: bỏ mã và không bắt khách chờ 60 giây. */
  cancelLast(purpose: OtpPurpose, email: string): void {
    const entry = this.entries.get(this.key(purpose, email));
    if (!entry) return;
    entry.code = null;
    entry.sentAt.pop();
  }

  private key(purpose: OtpPurpose, email: string) {
    return `${purpose}:${email}`;
  }

  private removeOld(now: number) {
    for (const [key, entry] of this.entries) {
      if (entry.expiresAt < now && entry.sentAt.every((t) => now - t >= HOUR_MS)) {
        this.entries.delete(key);
      }
    }
  }

  private tooMany(message: string): never {
    throw new HttpException({ statusCode: 429, message }, HttpStatus.TOO_MANY_REQUESTS);
  }
}
