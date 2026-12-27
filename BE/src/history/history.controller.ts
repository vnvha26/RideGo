import { Controller, Get, Param, Query, UseGuards } from '@nestjs/common';
import { ApiBearerAuth, ApiOperation, ApiQuery, ApiTags } from '@nestjs/swagger';
import { CurrentUser } from '../auth/current-user.decorator';
import { JwtAuthGuard, JwtPayload } from '../auth/jwt-auth.guard';
import { HistoryService } from './history.service';

@ApiTags('History')
@ApiBearerAuth()
@UseGuards(JwtAuthGuard)
@Controller('history')
export class HistoryController {
  constructor(private readonly historyService: HistoryService) {}

  @Get()
  @ApiOperation({ summary: 'Lấy lịch sử chuyến đi và lượt giữ xe đã hủy/hết hạn' })
  @ApiQuery({ name: 'filter', required: false, enum: ['all', 'unpaid', 'completed', 'cancelled'] })
  getHistory(
    @CurrentUser() user: JwtPayload,
    @Query('filter') filter?: string,
  ) {
    return this.historyService.getHistory(user.sub, filter);
  }

  @Get('trips/:id')
  @ApiOperation({ summary: 'Xem chi tiết một chuyến đi đã hoàn thành' })
  getTripDetail(@CurrentUser() user: JwtPayload, @Param('id') tripId: string) {
    return this.historyService.getTripDetail(user.sub, tripId);
  }
}
