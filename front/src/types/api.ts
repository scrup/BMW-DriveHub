export interface PaginatedResponse<T> {
  items: T[];
  total: number;
  page: number;
  pageSize: number;
  totalPages: number;
}

export interface PaginationParams {
  page?: number;
  pageSize?: number;
}

export interface ApiErrorPayload {
  status: number;
  code: string;
  message: string;
  detail?: string;
  details?: Record<string, string[]>;
}
