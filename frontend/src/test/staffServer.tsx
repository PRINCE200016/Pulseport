import { vi } from 'vitest';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { MotionGlobalConfig } from 'motion/react';
import '../i18n/i18n';
import { apiClient } from '../api/axios';
import { MotionProvider } from '../components/motion/motion';
import { staffRoutes } from '../features/staff/routes';
import { signIn } from './render';

// Shared fake backend and router for the Phase 7 staff screen tests

export type Reply = { status?: number; data?: unknown };
export type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

/** Answers /auth/me with the given plan features; other calls go to the handler, else 404. */
export const useServer = (handler: Handler, features: string[]) => {
  MotionGlobalConfig.skipAnimations = true;
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply =
      config.url === '/auth/me'
        ? { data: { id: 5, role: 'GYM_OWNER', fullName: 'Asha Kulkarni', planFeatures: features } }
        : handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

export const page = <T,>(items: T[]) => ({ items, page: 0, size: 100, totalItems: items.length, totalPages: items.length ? 1 : 0 });

/** Renders the staff area of the role at the path. */
export const renderStaff = (role: 'GYM_OWNER' | 'BRANCH_ADMIN', path: string) => {
  signIn(role, { branchId: role === 'BRANCH_ADMIN' ? 11 : null, fullName: 'Asha Kulkarni' });
  const base = role === 'GYM_OWNER' ? '/owner' : '/branch';
  const router = createMemoryRouter([{ path: base, children: staffRoutes(role) }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MotionProvider>
          <RouterProvider router={router} />
        </MotionProvider>
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

export const body = (config: InternalAxiosRequestConfig) => JSON.parse(config.data as string) as Record<string, unknown>;
