import type { AxiosRequestConfig } from 'axios';
import { apiClient } from './axios';
import type { ApiEnvelope } from './errors';
import type { components } from './schema';

/** DTOs generated from docs/openapi.json (npm run api:types). */
export type Schemas = components['schemas'];

/** Paginated lists (CLAUDE.md): page is 0-based, size max 100. */
export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

type Params = Record<string, string | number | boolean | undefined | null>;

/** Drops empty values so URLs stay clean and the backend sees only real filters. */
const clean = (params?: Params) =>
  params && Object.fromEntries(Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''));

/** Thin typed wrappers that unwrap the response envelope. */
export const http = {
  get: async <T>(url: string, params?: Params, config?: AxiosRequestConfig) =>
    (await apiClient.get<ApiEnvelope<T>>(url, { ...config, params: clean(params) })).data.data,
  post: async <T>(url: string, body?: unknown, config?: AxiosRequestConfig) =>
    (await apiClient.post<ApiEnvelope<T>>(url, body, config)).data.data,
  put: async <T>(url: string, body?: unknown, config?: AxiosRequestConfig) =>
    (await apiClient.put<ApiEnvelope<T>>(url, body, config)).data.data,
  patch: async <T>(url: string, body?: unknown) => (await apiClient.patch<ApiEnvelope<T>>(url, body)).data.data,
  // DELETE with a body (e.g. the gym name typed to confirm a permanent delete)
  delete: async <T>(url: string, body?: unknown) =>
    (await apiClient.delete<ApiEnvelope<T>>(url, body === undefined ? undefined : { data: body })).data.data,
};
