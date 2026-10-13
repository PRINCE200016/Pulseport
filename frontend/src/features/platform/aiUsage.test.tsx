import { afterEach, describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { platformRoutes } from './routes';
import { rangeIssue } from './AiUsage';

type Reply = { status?: number; data?: unknown };

const useServer = (handler: (config: InternalAxiosRequestConfig) => Reply | undefined) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'Not found' } };
    const status = reply.status ?? 200;
    const data = status < 400 ? { success: true, data: reply.data } : reply.data;
    const response = { status, data, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderPlatform = (path: string) => {
  signIn('PLATFORM_ADMIN');
  const router = createMemoryRouter([{ path: '/platform', children: platformRoutes }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

const report = {
  from: '2026-10-01',
  to: '2026-10-03',
  gymId: null,
  globalDailyCap: 200,
  totals: { requests: 11, tokens: 1000, members: 3, gyms: 2 },
  days: [
    { date: '2026-10-01', requests: 7, tokens: 620 },
    { date: '2026-10-02', requests: 0, tokens: 0 },
    { date: '2026-10-03', requests: 4, tokens: 380 },
  ],
  gyms: [
    { gymId: 7, gymCode: 'GYM0007', name: 'Iron Temple Fitness', status: 'ACTIVE', requests: 8, tokens: 700, members: 2, lastUsedOn: '2026-10-03' },
    { gymId: 12, gymCode: 'GYM0012', name: 'Shakti Fitness', status: 'GRACE', requests: 3, tokens: 300, members: 1, lastUsedOn: '2026-10-03' },
  ],
};

afterEach(() => vi.restoreAllMocks());

describe('AI usage range', () => {
  it('accepts open ends and up to 92 days, refuses an end before the start or longer ranges', () => {
    expect(rangeIssue(undefined, '2026-10-01')).toBeNull();
    expect(rangeIssue('2026-01-01', '2026-04-02')).toBeNull(); // 92 days
    expect(rangeIssue('2026-01-01', '2026-04-03')).toBe('tooLong');
    expect(rangeIssue('2026-10-05', '2026-10-01')).toBe('endBeforeStart');
  });
});

describe('AI usage screen', () => {
  it('passes the URL filters to the API and shows totals, the busiest day and each gym', async () => {
    const adapter = useServer((c) => (c.url === '/platform/ai-usage' ? { data: report } : c.url === '/platform/gyms/7' ? { data: { id: 7, name: 'Iron Temple Fitness' } } : undefined));
    renderPlatform('/platform/ai-usage?from=2026-10-01&to=2026-10-03&gymId=7');

    expect(await screen.findByText('11')).toBeInTheDocument();
    const call = adapter.mock.calls.map(([c]) => c).find((c) => c.url === '/platform/ai-usage')!;
    expect(call.params).toMatchObject({ from: '2026-10-01', to: '2026-10-03', gymId: '7' });
    expect(screen.getByText(/platform limit 200 replies a day/)).toBeInTheDocument();
    expect(screen.getByText(/11 AI replies in this range\. Busiest day: .*1 Oct.* with 7 replies\./)).toBeInTheDocument();
    const card = screen.getByRole('link', { name: /Shakti Fitness/ });
    expect(card).toHaveAttribute('href', '/platform/gyms/12');
    expect(within(card).getByText('3 AI replies · 1 member')).toBeInTheDocument();
  });

  it('explains an empty range', async () => {
    useServer((c) => (c.url === '/platform/ai-usage' ? { data: { ...report, totals: { requests: 0, tokens: 0, members: 0, gyms: 0 }, days: [], gyms: [] } } : undefined));
    renderPlatform('/platform/ai-usage');
    expect((await screen.findAllByText('No AI replies in this range.')).length).toBeGreaterThan(0);
  });

  it('does not call the API for a range the server would refuse', async () => {
    const adapter = useServer(() => undefined);
    renderPlatform('/platform/ai-usage?from=2026-10-05&to=2026-10-01');
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(adapter.mock.calls.some(([c]) => c.url === '/platform/ai-usage')).toBe(false);
  });
});
