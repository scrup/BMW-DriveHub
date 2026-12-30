import { MicroserviceApiError } from './apiError';

export function serviceIssue(error: unknown) {
  if (!(error instanceof MicroserviceApiError)) return null;
  const { status, code } = error;
  if (code === 'DIRECTORY_NOT_CONFIGURED') {
    return { title: 'User directory not configured', message: 'User Management requires a configured service account to access the directory.', transient: false };
  }
  if (code === 'TIMEOUT' || status === 408 || status === 504) {
    return { title: 'Response timed out', message: 'The service took too long to respond. Try again shortly.', transient: true };
  }
  if (status === 0) {
    return { title: 'Gateway unreachable', message: 'Check your connection and make sure the API gateway is running.', transient: true };
  }
  if (status === 502 || status === 503) {
    return { title: 'Service temporarily unavailable', message: 'The gateway could not get a valid response. Check the service and its connection.', transient: true };
  }
  if (status === 401) return { title: 'Authentication required', message: 'Retry after signing in. If this persists, check service authentication.', transient: false };
  if (status === 403) return { title: 'Access denied', message: 'Check your account permissions for this operation.', transient: false };
  if (status >= 500) return { title: 'Server error', message: 'The service could not complete the request. Check its logs or try again later.', transient: false };
  return null;
}

export function retryRead(count: number, error: unknown) {
  return count < 1 && serviceIssue(error)?.transient === true;
}
