const rawGatewayUrl = import.meta.env.VITE_API_GATEWAY_URL;
const rawPreviewFlag = import.meta.env.VITE_USE_PREVIEW_DATA;

export const API_GATEWAY_BASE_URL: string =
  typeof rawGatewayUrl === 'string' && rawGatewayUrl.trim().length > 0
    ? rawGatewayUrl.trim().replace(/\/+$/, '')
    : 'http://localhost:8080';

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
