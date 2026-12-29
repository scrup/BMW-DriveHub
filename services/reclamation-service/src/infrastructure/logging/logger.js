import pino from 'pino';

export function createLogger(config) {
  const options = {
    level: config.logLevel,
    base: {
      service: 'reclamation-service',
      env: config.nodeEnv,
    },
  };

  if (config.nodeEnv === 'development') {
    options.transport = {
      target: 'pino-pretty',
      options: {
        colorize: true,
        translateTime: 'SYS:standard',
      },
    };
  }

  return pino(options);
}
