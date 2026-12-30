import 'dotenv/config';
import { z } from 'zod';

const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'production', 'test']).default('development'),
  PORT: z.coerce.number().int().positive().default(3005),
  LOG_LEVEL: z
    .enum(['fatal', 'error', 'warn', 'info', 'debug', 'trace', 'silent'])
    .default('info'),
  CORS_ORIGIN: z.string().default('*'),
  MONGODB_URI: z.string().min(1).default('mongodb://localhost:27017/reclamations'),
  JWT_SECRET: z.string().min(1).optional(),
  JWT_ISSUER: z.string().optional(),
  JWT_AUDIENCE: z.string().optional(),
  KEYCLOAK_ISSUER: z.string().optional(),
  KEYCLOAK_JWKS_URL: z.string().optional(),
  KEYCLOAK_AUDIENCE: z.string().optional(),
  AUTH_PROXY_SECRET: z.string().optional(),
  UPLOAD_DIR: z.string().min(1).default('uploads'),
  MAX_FILE_SIZE_MB: z.coerce.number().positive().default(5),
  ALLOWED_MIME_TYPES: z
    .string()
    .default('image/jpeg,image/png,image/webp,application/pdf,text/plain'),
  MAX_SUIVIS_PER_RECLAMATION: z.coerce.number().int().positive().default(100),
  MAX_PIECES_JOINTES_PER_RECLAMATION: z.coerce.number().int().positive().default(10),
  SERVICE_NAME: z.string().min(1).default('RECLAMATION-SERVICE'),
  EUREKA_ENABLED: z.union([
    z.boolean(),
    z.enum(['true', 'false']).transform((value) => value === 'true'),
  ]).default(true),
  EUREKA_URL: z.string().url().default('http://100.102.13.71:8761/eureka/'),
  EUREKA_INSTANCE_IP: z.string().optional(),
  EUREKA_HEARTBEAT_MS: z.coerce.number().int().positive().default(30000),
  RESERVATION_SERVICE_NAME: z.string().min(1).default('RESERVATION-ORDER-SERVICE'),
  RESERVATION_SERVICE_URL: z.preprocess(
    (value) => (typeof value === 'string' && value.trim() === '' ? undefined : value),
    z.string().url().optional()
  ),
  RESERVATION_REQUEST_TIMEOUT_MS: z.coerce.number().int().positive().default(3000),
  RABBITMQ_ENABLED: z.union([
    z.boolean(),
    z.enum(['true', 'false']).transform((value) => value === 'true'),
  ]).default(false),
  RABBITMQ_URL: z.string().optional(),
});

export function loadConfig(envSource = process.env) {
  const parsed = envSchema.safeParse(envSource);
  if (!parsed.success) {
    const formatted = parsed.error.issues
      .map((issue) => `${issue.path.join('.')}: ${issue.message}`)
      .join('; ');
    throw new Error(`Configuration environnement invalide : ${formatted}`);
  }

  const data = parsed.data;

  if (data.NODE_ENV === 'production' && !data.JWT_SECRET && !data.KEYCLOAK_ISSUER && !data.AUTH_PROXY_SECRET) {
    throw new Error('Une configuration d’authentification (JWT_SECRET, KEYCLOAK_ISSUER ou AUTH_PROXY_SECRET) est obligatoire en production');
  }

  const jwtSecret = data.JWT_SECRET || 'dev-secret-key-change-me-32-characters';
  const keycloakIssuer =
    data.KEYCLOAK_ISSUER !== undefined
      ? data.KEYCLOAK_ISSUER.trim() || undefined
      : 'http://localhost:8081/realms/car-platform';
  const keycloakJwksUrl =
    data.KEYCLOAK_JWKS_URL?.trim() ||
    (keycloakIssuer ? `${keycloakIssuer.replace(/\/+$/, '')}/protocol/openid-connect/certs` : undefined);
  const keycloakAudience =
    data.KEYCLOAK_AUDIENCE !== undefined
      ? data.KEYCLOAK_AUDIENCE.trim() || undefined
      : 'car-platform-gateway';

  return Object.freeze({
    nodeEnv: data.NODE_ENV,
    port: data.PORT,
    logLevel: data.NODE_ENV === 'test' ? 'silent' : data.LOG_LEVEL,
    corsOrigin: data.CORS_ORIGIN,
    mongodbUri: data.MONGODB_URI,
    jwt: Object.freeze({
      secret: jwtSecret,
      issuer: data.JWT_ISSUER || undefined,
      audience: data.JWT_AUDIENCE || undefined,
    }),
    keycloak: Object.freeze({
      issuer: keycloakIssuer,
      jwksUrl: keycloakJwksUrl,
      audience: keycloakAudience,
    }),
    authProxySecret: data.AUTH_PROXY_SECRET?.trim() || undefined,
    upload: Object.freeze({
      dir: data.UPLOAD_DIR,
      maxFileSizeBytes: Math.floor(data.MAX_FILE_SIZE_MB * 1024 * 1024),
      allowedMimeTypes: data.ALLOWED_MIME_TYPES.split(',')
        .map((m) => m.trim())
        .filter(Boolean),
    }),
    limits: Object.freeze({
      maxSuivis: data.MAX_SUIVIS_PER_RECLAMATION,
      maxPiecesJointes: data.MAX_PIECES_JOINTES_PER_RECLAMATION,
    }),
    serviceName: data.SERVICE_NAME,
    eureka: Object.freeze({
      enabled: data.EUREKA_ENABLED,
      url: data.EUREKA_URL,
      instanceIp: data.EUREKA_INSTANCE_IP?.trim() || undefined,
      heartbeatMs: data.EUREKA_HEARTBEAT_MS,
    }),
    reservation: Object.freeze({
      serviceName: data.RESERVATION_SERVICE_NAME,
      serviceUrl: data.RESERVATION_SERVICE_URL?.replace(/\/+$/, '') || undefined,
      timeoutMs: data.RESERVATION_REQUEST_TIMEOUT_MS,
    }),
    rabbitmq: Object.freeze({
      enabled: data.RABBITMQ_ENABLED,
      url: data.RABBITMQ_URL?.trim() || undefined,
    }),
  });
}
