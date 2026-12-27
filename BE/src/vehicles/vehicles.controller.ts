import { Controller, Get, Param, Query } from '@nestjs/common';
import { ApiOperation, ApiQuery, ApiTags } from '@nestjs/swagger';
import { VehiclesService } from './vehicles.service';

@ApiTags('Vehicles')
@Controller('vehicles')
export class VehiclesController {
  constructor(private readonly vehiclesService: VehiclesService) {}

  @Get()
  @ApiOperation({ summary: 'Danh sách xe kèm trạng thái khả dụng thực tế' })
  @ApiQuery({ name: 'stationId', required: false, type: String })
  @ApiQuery({
    name: 'vehicleType',
    required: false,
    enum: ['electric_motorbike', 'electric_bike', 'bicycle'],
  })
  @ApiQuery({ name: 'onlyAvailable', required: false, type: Boolean })
  @ApiQuery({ name: 'search', required: false, type: String })
  findAll(
    @Query('stationId') stationId?: string,
    @Query('vehicleType') vehicleType?: string,
    @Query('onlyAvailable') onlyAvailable?: string,
    @Query('search') search?: string,
  ) {
    return this.vehiclesService.findAll({
      stationId,
      vehicleType,
      onlyAvailable: onlyAvailable === 'true',
      search,
    });
  }

  @Get(':id')
  @ApiOperation({ summary: 'Chi tiết một xe cụ thể' })
  findOne(@Param('id') id: string) {
    return this.vehiclesService.findOne(id);
  }
}
