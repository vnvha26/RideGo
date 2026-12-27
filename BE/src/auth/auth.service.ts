import {
  BadRequestException,
  ConflictException,
  ForbiddenException,
  Injectable,
  UnauthorizedException,
} from '@nestjs/common';
import { JwtService } from '@nestjs/jwt';
import * as bcrypt from 'bcryptjs';
import { DatabaseService } from '../database/database.service';
import { ForgotPasswordDto, ResetPasswordDto } from './dto/forgot-password.dto';
import { LoginDto } from './dto/login.dto';
import { RegisterDto } from './dto/register.dto';
import { SendRegisterCodeDto } from './dto/send-register-code.dto';
import { MailService } from './mail.service';
import { OTP_RESEND_SECONDS, OtpPurpose, OtpService } from './otp.service';

interface UserRow {
  id: string;
  email: string;
  phone: string | null;
  password_hash: string;
  full_name: string;
  account_status: string;
  reserve_blocked_until: string | null;
  created_at: string;
}

@Injectable()
export class AuthService {
  constructor(
    private readonly db: DatabaseService,
    private readonly jwtService: JwtService,
    private readonly otp: OtpService,
    private readonly mail: MailService,
  ) {}

  async sendRegisterCode(dto: SendRegisterCodeDto) {
    // Báo trùng ngay từ bước này, khách không phải chờ email rồi mới biết
    await this.assertNotRegistered(dto.email, dto.phone);
    await this.sendCode('register', dto.email);
    return { resendAfterSeconds: OTP_RESEND_SECONDS };
  }

  async register(dto: RegisterDto) {
    this.otp.check('register', dto.email, dto.code);
    await this.assertNotRegistered(dto.email, dto.phone);
    const passwordHash = await bcrypt.hash(dto.password, 10);

    const result = await this.db.query<UserRow>(
      `INSERT INTO users (email, phone, password_hash, full_name, email_verified_at)
       VALUES ($1, $2, $3, $4, now())
       RETURNING id, email, phone, full_name, account_status, reserve_blocked_until, created_at`,
      [dto.email, dto.phone, passwordHash, dto.fullName],
    );
    this.otp.consume('register', dto.email);

    const user = result.rows[0];
    const accessToken = await this.signToken(user.id, user.email);

    return {
      accessToken,
      user: this.toPublicUser(user),
    };
  }

  async forgotPassword(dto: ForgotPasswordDto) {
    const result = await this.db.query(
      `SELECT 1 FROM users
       WHERE lower(btrim(email)) = $1 AND account_status = 'active'`,
      [dto.email],
    );
    // Email chưa đăng ký vẫn trả lời giống hệt, để không ai dò được email nào có tài khoản
    if (result.rows.length > 0) {
      await this.sendCode('reset', dto.email);
    } else {
      this.otp.create('reset', dto.email);
    }
    return { resendAfterSeconds: OTP_RESEND_SECONDS };
  }

  async resetPassword(dto: ResetPasswordDto) {
    this.otp.check('reset', dto.email, dto.code);
    const passwordHash = await bcrypt.hash(dto.password, 10);

    const result = await this.db.query<UserRow>(
      `UPDATE users
       SET password_hash = $2,
           email_verified_at = COALESCE(email_verified_at, now())
       WHERE lower(btrim(email)) = $1 AND account_status = 'active'
       RETURNING id, email, phone, full_name, account_status, reserve_blocked_until, created_at`,
      [dto.email, passwordHash],
    );
    const user = result.rows[0];
    if (!user) {
      throw new BadRequestException('Tài khoản không tồn tại hoặc đã bị khóa');
    }
    this.otp.consume('reset', dto.email);

    return {
      accessToken: await this.signToken(user.id, user.email),
      user: this.toPublicUser(user),
    };
  }

  private async sendCode(purpose: OtpPurpose, email: string) {
    const code = this.otp.create(purpose, email);
    try {
      await this.mail.sendCode(purpose, email, code);
    } catch (err) {
      this.otp.cancelLast(purpose, email);
      throw err;
    }
  }

  private async assertNotRegistered(email: string, phone: string) {
    // Tài khoản tạo từ trước có thể còn lưu số dạng 0912345678
    const localPhone = phone.replace(/^\+84/, '0');
    const result = await this.db.query<{ email_taken: boolean }>(
      `SELECT lower(btrim(email)) = $1 AS email_taken
       FROM users
       WHERE lower(btrim(email)) = $1 OR phone IN ($2, $3)
       ORDER BY email_taken DESC
       LIMIT 1`,
      [email, phone, localPhone],
    );
    if (result.rows[0]) {
      throw new ConflictException(
        result.rows[0].email_taken
          ? 'Email đã được đăng ký'
          : 'Số điện thoại đã được đăng ký',
      );
    }
  }

  async login(dto: LoginDto) {
    const result = await this.db.query<UserRow>(
      `SELECT id, email, phone, password_hash, full_name, account_status, reserve_blocked_until, created_at
       FROM users
       WHERE lower(btrim(email)) = lower(btrim($1))`,
      [dto.email],
    );

    const user = result.rows[0];
    if (!user) {
      throw new UnauthorizedException('Email hoặc mật khẩu không đúng');
    }

    if (user.account_status !== 'active') {
      throw new ForbiddenException('Tài khoản đã bị khóa hoặc đã xóa');
    }

    const valid = await bcrypt.compare(dto.password, user.password_hash);
    if (!valid) {
      throw new UnauthorizedException('Email hoặc mật khẩu không đúng');
    }

    await this.db.query(
      `UPDATE users SET last_login_at = now() WHERE id = $1`,
      [user.id],
    );

    const accessToken = await this.signToken(user.id, user.email);

    return {
      accessToken,
      user: this.toPublicUser(user),
    };
  }

  async getMe(userId: string) {
    const result = await this.db.query<UserRow>(
      `SELECT id, email, phone, full_name, account_status, reserve_blocked_until, created_at
       FROM users
       WHERE id = $1 AND account_status = 'active'`,
      [userId],
    );

    const user = result.rows[0];
    if (!user) {
      throw new UnauthorizedException('Tài khoản không tồn tại hoặc đã bị khóa');
    }

    return this.toPublicUser(user);
  }

  private signToken(userId: string, email: string): Promise<string> {
    return this.jwtService.signAsync({ sub: userId, email });
  }

  private toPublicUser(row: Omit<UserRow, 'password_hash'>) {
    return {
      id: row.id,
      email: row.email,
      phone: row.phone,
      fullName: row.full_name,
      accountStatus: row.account_status,
      reserveBlockedUntil: row.reserve_blocked_until,
      createdAt: row.created_at,
    };
  }
}
