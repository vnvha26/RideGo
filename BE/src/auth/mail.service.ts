import { Injectable, Logger, ServiceUnavailableException } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { createTransport } from 'nodemailer';
import { OTP_TTL_MINUTES, OtpPurpose } from './otp.service';

const GMAIL_APP_PASSWORD_LENGTH = 16;

/**
 * Gửi mã xác thực bằng Gmail (MAIL_USER, MAIL_APP_PASSWORD trong .env).
 * Chưa cấu hình thì in mã ra terminal để vẫn chạy thử được.
 */
@Injectable()
export class MailService {
  private readonly logger = new Logger(MailService.name);
  private readonly user: string;
  private readonly password: string;

  constructor(config: ConfigService) {
    this.user = config.get<string>('MAIL_USER', '').trim();
    // Google hiển thị mật khẩu ứng dụng thành 4 nhóm cách nhau bởi khoảng trắng
    this.password = config.get<string>('MAIL_APP_PASSWORD', '').replace(/\s/g, '');

    if (!this.user || !this.password) {
      this.logger.warn('Chưa điền MAIL_USER / MAIL_APP_PASSWORD: mã xác thực sẽ in ra terminal.');
    } else if (!this.isReady()) {
      this.logger.warn(
        `MAIL_APP_PASSWORD phải có ${GMAIL_APP_PASSWORD_LENGTH} ký tự, hiện có ${this.password.length}: ` +
          'mã xác thực sẽ in ra terminal thay vì gửi email.',
      );
    }
  }

  async sendCode(purpose: OtpPurpose, to: string, code: string): Promise<void> {
    if (!this.isReady()) {
      this.logger.warn(`[KHÔNG GỬI EMAIL] Mã xác thực của ${to}: ${code}`);
      return;
    }

    const action = purpose === 'register' ? 'đăng ký tài khoản' : 'đặt lại mật khẩu';
    try {
      await createTransport({
        service: 'gmail',
        auth: { user: this.user, pass: this.password },
        connectionTimeout: 6000,
        greetingTimeout: 6000,
        socketTimeout: 8000,
      }).sendMail({
        from: { name: 'RideGo', address: this.user },
        to,
        subject: `${code} là mã xác thực RideGo của bạn`,
        text:
          `Mã ${action} RideGo của bạn là: ${code}\n` +
          `Mã có hiệu lực trong ${OTP_TTL_MINUTES} phút. Không đưa mã này cho bất kỳ ai.\n` +
          'Nếu bạn không yêu cầu, hãy bỏ qua email này.',
        html: `
          <div style="font-family:Arial,sans-serif;max-width:420px;margin:0 auto;padding:24px;color:#172321">
            <h2 style="color:#00796B;margin:0 0 16px">RideGo</h2>
            <p>Mã ${action} của bạn là:</p>
            <p style="font-size:32px;font-weight:bold;letter-spacing:8px;background:#E6F4F1;border-radius:12px;padding:16px;text-align:center">${code}</p>
            <p>Mã có hiệu lực trong ${OTP_TTL_MINUTES} phút. Không đưa mã này cho bất kỳ ai.</p>
            <p style="color:#60736F;font-size:13px">Nếu bạn không yêu cầu, hãy bỏ qua email này.</p>
          </div>`,
      });
    } catch (err) {
      const { code: errorCode, responseCode } = err as { code?: string; responseCode?: number };
      this.logger.error(
        errorCode === 'EAUTH'
          ? 'Gmail từ chối đăng nhập: kiểm tra lại MAIL_USER và MAIL_APP_PASSWORD trong .env.'
          : `Gửi email thất bại (${errorCode ?? 'không rõ'} ${responseCode ?? ''})`,
      );
      throw new ServiceUnavailableException('Chưa gửi được email xác thực. Vui lòng thử lại sau.');
    }
  }

  private isReady(): boolean {
    return Boolean(this.user) && this.password.length === GMAIL_APP_PASSWORD_LENGTH;
  }
}
