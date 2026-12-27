import {
  Body,
  Controller,
  Delete,
  Get,
  Param,
  Post,
  UseGuards,
} from '@nestjs/common';
import { ApiBearerAuth, ApiOperation, ApiTags } from '@nestjs/swagger';
import { CurrentUser } from '../auth/current-user.decorator';
import { JwtAuthGuard, JwtPayload } from '../auth/jwt-auth.guard';
import { CancelReservationDto } from './dto/cancel-reservation.dto';
import { CreateReservationDto } from './dto/create-reservation.dto';
import { ReservationsService } from './reservations.service';

@ApiTags('Reservations')
@ApiBearerAuth()
@UseGuards(JwtAuthGuard)
@Controller('reservations')
export class ReservationsController {
  constructor(private readonly reservationsService: ReservationsService) {}

  @Post()
  @ApiOperation({ summary: 'Đặt giữ xe miễn phí (10–15 phút)' })
  create(@CurrentUser() user: JwtPayload, @Body() dto: CreateReservationDto) {
    return this.reservationsService.create(user.sub, dto);
  }

  @Get('active')
  @ApiOperation({ summary: 'Lấy lượt giữ xe đang hoạt động của tài khoản' })
  getActive(@CurrentUser() user: JwtPayload) {
    return this.reservationsService.getActive(user.sub);
  }

  @Delete(':id')
  @ApiOperation({ summary: 'Hủy lượt giữ xe đang hoạt động' })
  cancel(
    @CurrentUser() user: JwtPayload,
    @Param('id') id: string,
    @Body() dto?: CancelReservationDto,
  ) {
    return this.reservationsService.cancel(user.sub, id, dto?.reason);
  }
}
