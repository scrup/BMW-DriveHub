const rawGatewayUrl = import.meta.env.VITE_API_GATEWAY_URL;
const rawPreviewFlag = import.meta.env.VITE_USE_PREVIEW_DATA;
const rawEventPreviewFlag = import.meta.env.VITE_USE_EVENT_PREVIEW;

export const API_GATEWAY_BASE_URL: string =
  typeof rawGatewayUrl === 'string' && rawGatewayUrl.trim().length > 0
    ? rawGatewayUrl.trim().replace(/\/+$/, '')
    : 'http://localhost:8080';

/**
 * Use the Vite gateway proxy during development. In a build, use the configured
 * gateway URL or same-origin routing when the frontend shares its origin.
 */
export const EVENT_SERVICE_BASE_URL: string =
  !import.meta.env.DEV && rawGatewayUrl?.trim() ? API_GATEWAY_BASE_URL : '';

/**
 * Independent toggle for Event Service live backend connection, leaving other
 * microservices in Preview Mode when no API Gateway is running.
 */
export function isEventServicePreviewEnabled(): boolean {
  return rawEventPreviewFlag === 'true';
}

/**
 * Preview mode is enabled strictly for local/sandbox UI previews when
 * VITE_USE_PREVIEW_DATA is explicitly "true" or when no external gateway URL is set.
 */
export function isPreviewModeEnabled(): boolean {
  if (rawPreviewFlag === 'false') {
    return false;
  }
  if (rawPreviewFlag === 'true') {
    return true;
  }
  return !rawGatewayUrl;
}
