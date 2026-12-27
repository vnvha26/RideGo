import {
  Body,
  Controller,
  Get,
  HttpCode,
  HttpStatus,
  Param,
  Post,
  UseGuards,
} from '@nestjs/common';
import { ApiBearerAuth, ApiOperation, ApiTags } from '@nestjs/swagger';
import { CurrentUser } from '../auth/current-user.decorator';
import { JwtAuthGuard, JwtPayload } from '../auth/jwt-auth.guard';
import { CompleteTripDto } from './dto/complete-trip.dto';
import { StartTripDto } from './dto/start-trip.dto';
import { VerifyQrDto } from './dto/verify-qr.dto';
import { TripsService } from './trips.service';

@ApiTags('Trips')
@ApiBearerAuth()
@UseGuards(JwtAuthGuard)
@Controller('trips')
export class TripsController {
  constructor(private readonly tripsService: TripsService) {}

  @Post('verify-qr')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: 'Kiểm tra mã QR hoặc mã xe trước khi mở khóa' })
  verifyQr(@CurrentUser() user: JwtPayload, @Body() dto: VerifyQrDto) {
    return this.tripsService.verifyQr(user.sub, dto.code, dto);
  }

  @Post('start')
  @ApiOperation({ summary: 'Xác nhận mở khóa và bắt đầu chuyến đi' })
  startTrip(@CurrentUser() user: JwtPayload, @Body() dto: StartTripDto) {
    return this.tripsService.startTrip(user.sub, dto.vehicleId, dto);
  }

  @Get('ongoing')
  @ApiOperation({ summary: 'Lấy chuyến đi đang chạy hiện tại của tài khoản' })
  getOngoing(@CurrentUser() user: JwtPayload) {
    return this.tripsService.getOngoing(user.sub);
  }

  @Post(':id/complete')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: 'Kết thúc chuyến đi, chỉ khi đang đứng sát một trạm' })
  completeTrip(
    @CurrentUser() user: JwtPayload,
    @Param('id') tripId: string,
    @Body() dto: CompleteTripDto,
  ) {
    return this.tripsService.completeTrip(user.sub, tripId, dto);
  }
}
