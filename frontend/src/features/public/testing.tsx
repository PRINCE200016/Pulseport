import type { ReactElement } from 'react';
import { render } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { vi } from 'vitest';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import '../../i18n/i18n';

type Reply = { status: number; data?: unknown; headers?: Record<string, string> };

/** Fake backend on the shared API client (same approach as src/api/axios.test.ts). */
export const useServer = (handler: (config: InternalAxiosRequestConfig) => Reply) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const { status, data = {}, headers = {} } = handler(config);
    const response = { status, data, headers, config, statusText: '' };
    if (status >= 400) throw new AxiosError('request failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

export const ok = (data?: unknown): Reply => ({ status: 200, data: { success: true, data } });
export const fail = (status: number, errorCode: string, extra: object = {}, headers: Record<string, string> = {}): Reply => ({
  status,
  data: { success: false, errorCode, message: `${errorCode} message`, requestId: 'req123', ...extra },
  headers,
});

const Where = () => <div data-testid="where">{useLocation().pathname}</div>;

/** Renders one route at a path; any other path renders its pathname in data-testid="where". */
export const renderRoute = (path: string, routePath: string, element: ReactElement) => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={routePath} element={element} />
          <Route path="*" element={<Where />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
};
