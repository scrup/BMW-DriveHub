import { Injectable, Logger, OnApplicationBootstrap, OnApplicationShutdown } from '@nestjs/common';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const { Eureka } = require('eureka-js-client') as typeof import('eureka-js-client');

@Injectable()
export class EurekaService implements OnApplicationBootstrap, OnApplicationShutdown {
  private readonly logger = new Logger(EurekaService.name);
  private client?: InstanceType<typeof Eureka>;

  onApplicationBootstrap() {
    const app = process.env.SERVICE_NAME ?? 'RESERVATION-ORDER-SERVICE';
    const host = process.env.SERVICE_HOST ?? 'localhost';
    const port = Number(process.env.PORT ?? 3001);

    this.client = new Eureka({
      instance: {
        app,
        instanceId: `${app}:${host}:${port}`,
        hostName: host,
        ipAddr: process.env.SERVICE_IP ?? '127.0.0.1',
        port: { $: port, '@enabled': true },
        vipAddress: app,
        statusPageUrl: `http://${host}:${port}/health`,
        healthCheckUrl: `http://${host}:${port}/health`,
        dataCenterInfo: {
          '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
          name: 'MyOwn',
        },
      },
      eureka: {
        host: process.env.EUREKA_HOST ?? 'localhost',
        port: Number(process.env.EUREKA_PORT ?? 8761),
        servicePath: '/eureka/apps/',
        maxRetries: 10,
        requestRetryDelay: 2000,
      },
    });

    this.logger.log(`Connexion à Eureka pour ${app}...`);
    this.client.start((error) => {
      if (error) this.logger.error(`Échec Eureka : ${error}`);
      else this.logger.log(`${app} enregistré dans Eureka`);
    });
  }

  onApplicationShutdown() {
    this.client?.stop();
  }
}