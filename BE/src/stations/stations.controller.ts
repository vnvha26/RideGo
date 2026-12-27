import { Controller, Get, Query } from '@nestjs/common';
import { ApiOperation, ApiQuery, ApiTags } from '@nestjs/swagger';
import { StationsService } from './stations.service';

@ApiTags('Stations')
@Controller('stations')
export class StationsController {
  constructor(private readonly stationsService: StationsService) {}

  @Get()
  @ApiOperation({ summary: 'Danh sách trạm kèm số xe trống thực tế' })
  @ApiQuery({ name: 'lat', required: false, type: Number, example: 10.772 })
  @ApiQuery({ name: 'lng', required: false, type: Number, example: 106.698 })
  findAll(@Query('lat') lat?: string, @Query('lng') lng?: string) {
    const parsedLat = lat !== undefined ? Number(lat) : undefined;
    const parsedLng = lng !== undefined ? Number(lng) : undefined;
    return this.stationsService.findAll(parsedLat, parsedLng);
  }
}
