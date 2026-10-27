import type { AxiosError } from 'axios';

/** Error envelope (CLAUDE.md): { success, data, message, errorCode, fieldErrors, requestId }. */
export interface FieldError {
  field: string;
  message: string;
}

export interface ApiEnvelope<T> {
  success: boolean;
  data: T;
  message?: string;
  errorCode?: string;
  fieldErrors?: FieldError[];
  requestId?: string;
}

export interface ApiError {
  status?: number;
  code: string;
  message?: string;
  fieldErrors: FieldError[];
  requestId?: string;
  /** Seconds, from the Retry-After header of a 429. */
  retryAfter?: number;
  /** The envelope's data; only a few errors carry any (PHONE_IN_USE, D68). */
  data?: unknown;
}

export const toApiError = (error: unknown): ApiError => {
  const axiosError = error as AxiosError<Partial<ApiEnvelope<unknown>>>;
  const response = axiosError?.response;
  if (!response) {
    return { code: navigator.onLine ? 'NETWORK_ERROR' : 'OFFLINE', fieldErrors: [] };
  }
  const retryAfterHeader = Number(response.headers?.['retry-after']);
  return {
    status: response.status,
    code: response.data?.errorCode ?? (response.status >= 500 ? 'INTERNAL_ERROR' : 'UNKNOWN'),
    message: response.data?.message,
    fieldErrors: response.data?.fieldErrors ?? [],
    requestId: response.data?.requestId,
    retryAfter: Number.isFinite(retryAfterHeader) ? retryAfterHeader : undefined,
    data: response.data?.data,
  };
};

/**
 * Account and gym states that leave the signed-in area (Design.md 9). Each maps to its status page;
 * the API message travels in navigation state (the rejection reason, for example).
 */
export const statusRouteFor = (code: string): string | null =>
  ({
    ACCOUNT_PENDING: '/pending',
    ACCOUNT_REJECTED: '/rejected',
    GYM_REJECTED: '/rejected',
    ACCOUNT_INACTIVE: '/inactive?reason=account',
    BRANCH_INACTIVE: '/inactive?reason=branch',
    GYM_BLOCKED: '/unavailable?reason=blocked',
    GYM_ON_HOLD: '/unavailable?reason=on-hold',
    GYM_PENDING_DELETION: '/unavailable?reason=pending-deletion',
    PASSWORD_CHANGE_REQUIRED: '/change-password',
  })[code] ?? null;
