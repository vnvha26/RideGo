import { Controller, Get, ServiceUnavailableException } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { DatabaseService } from '../database/database.service';

@ApiTags('Health')
@Controller('health')
export class HealthController {
  constructor(private readonly db: DatabaseService) {}

  @Get()
  @ApiOperation({ summary: 'Check API and PostgreSQL database connectivity' })
  async check() {
    try {
      const result = await this.db.query<{ now: string }>('SELECT now() AS now');
      return {
        status: 'ok',
        database: 'connected',
        timestamp: result.rows[0].now,
      };
    } catch (error) {
      throw new ServiceUnavailableException({
        status: 'error',
        database: 'disconnected',
        message: error instanceof Error ? error.message : 'Database connection failed',
      });
    }
  }
}
