import { Body, Controller, Get, HttpCode, HttpStatus, Param, Post, UseGuards } from '@nestjs/common';
import { ApiBearerAuth, ApiOperation, ApiTags } from '@nestjs/swagger';
import { CurrentUser } from '../auth/current-user.decorator';
import { JwtAuthGuard, JwtPayload } from '../auth/jwt-auth.guard';
import { CreatePaymentDto } from './dto/create-payment.dto';
import { MockConfirmPaymentDto } from './dto/mock-confirm-payment.dto';
import { PaymentsService } from './payments.service';

@ApiTags('Payments')
@ApiBearerAuth()
@UseGuards(JwtAuthGuard)
@Controller('payments')
export class PaymentsController {
  constructor(private readonly paymentsService: PaymentsService) {}

  @Post()
  @ApiOperation({ summary: 'Tạo phiên thanh toán mô phỏng (VNPay / MoMo) cho chuyến đi hoặc phí giữ xe' })
  create(@CurrentUser() user: JwtPayload, @Body() dto: CreatePaymentDto) {
    return this.paymentsService.create(user.sub, dto);
  }

  @Post(':id/mock-confirm')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: 'Xác nhận kết quả thanh toán mô phỏng (succeeded / failed)' })
  mockConfirm(
    @CurrentUser() user: JwtPayload,
    @Param('id') paymentId: string,
    @Body() dto: MockConfirmPaymentDto,
  ) {
    return this.paymentsService.mockConfirm(user.sub, paymentId, dto.result);
  }

  @Get('trip/:tripId')
  @ApiOperation({ summary: 'Lấy trạng thái thanh toán mới nhất của chuyến đi' })
  getByTrip(@CurrentUser() user: JwtPayload, @Param('tripId') tripId: string) {
    return this.paymentsService.getByTrip(user.sub, tripId);
  }
}
